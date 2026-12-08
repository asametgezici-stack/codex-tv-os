package com.custom.miboxlauncher;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Native HLS Master Playlist parser and high-resolution stream lock engine.
 *
 * Why this matters on Android 9 MediaPlayer/NuPlayer:
 * NuPlayer defaults to variant #0 (often 360p/480p on TRT & broadcaster playlists!)
 * and exposes no manual track/variant selection API. By parsing the master .m3u8,
 * we expose every published quality tier (4K 2160p, 1440p QHD, 1080p FHD, 720p, 480p, 360p)
 * and lock playback directly to the highest quality (or the user's chosen resolution).
 */
public class HlsQualityResolver {

    public static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 9; MiBox) AppleWebKit/537.36";

    public static class Variant {
        public final int width;
        public final int height;
        public final long bandwidth; // bps
        public final float frameRate;
        public final String codecs;
        public final String audioGroup;
        public final String resolvedUrl;
        public final String rawStreamInf;

        public Variant(int width, int height, long bandwidth, float frameRate,
                       String codecs, String audioGroup, String resolvedUrl, String rawStreamInf) {
            this.width = width;
            this.height = height;
            this.bandwidth = bandwidth;
            this.frameRate = frameRate;
            this.codecs = codecs;
            this.audioGroup = audioGroup;
            this.resolvedUrl = resolvedUrl;
            this.rawStreamInf = rawStreamInf;
        }

        public String getQualityLabel() {
            if (height >= 2000) return "2160p 4K UHD";
            if (height >= 1350) return "1440p QHD";
            if (height >= 1000) return "1080p Full HD";
            if (height >= 700) return "720p HD";
            if (height >= 540) return height + "p";
            if (height > 0) return height + "p SD";
            if (bandwidth >= 6_000_000) return "Yüksek (HD+)";
            if (bandwidth >= 2_000_000) return "Orta-Yüksek";
            return "Standart";
        }

        public String getShortBadge() {
            if (height >= 2000) return "4K UHD";
            if (height >= 1350) return "1440p QHD";
            if (height >= 1000) return "1080p FHD";
            if (height >= 700) return "720p HD";
            if (height > 0) return height + "p";
            return "CANLI";
        }

        public String getMetaDetails() {
            StringBuilder sb = new StringBuilder();
            if (width > 0 && height > 0) {
                sb.append(width).append("×").append(height);
            }
            if (frameRate >= 23f) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append(Math.round(frameRate)).append(" fps");
            }
            if (bandwidth > 0) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append(String.format(Locale.US, "%.1f Mbps", bandwidth / 1_000_000.0));
            }
            return sb.toString();
        }
    }

    public static class ResolvedPlaylist {
        public final String originalUrl;
        public final String masterUrl;
        public final List<Variant> variants; // Sorted highest quality -> lowest quality
        public final List<String> resolvedAudioMediaLines; // External #EXT-X-MEDIA:TYPE=AUDIO lines with absolute URI

        public ResolvedPlaylist(String originalUrl, String masterUrl,
                                List<Variant> variants, List<String> resolvedAudioMediaLines) {
            this.originalUrl = originalUrl;
            this.masterUrl = masterUrl;
            this.variants = variants;
            this.resolvedAudioMediaLines = resolvedAudioMediaLines;
        }

        public boolean hasSeparateAudio() {
            return resolvedAudioMediaLines != null && !resolvedAudioMediaLines.isEmpty();
        }

        /**
         * Builds a synthetic single-variant HLS master playlist (for separate-audio streams)
         * so Android MediaPlayer locks to this exact resolution while keeping full audio sync.
         */
        public String buildLockedMasterM3u8(Variant v) {
            StringBuilder sb = new StringBuilder();
            sb.append("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-INDEPENDENT-SEGMENTS\n");
            if (resolvedAudioMediaLines != null) {
                for (String audioLine : resolvedAudioMediaLines) {
                    if (v.audioGroup == null || v.audioGroup.isEmpty()
                        || audioLine.contains("GROUP-ID=\"" + v.audioGroup + "\"")) {
                        sb.append(audioLine).append('\n');
                    }
                }
            }
            sb.append(v.rawStreamInf).append('\n');
            sb.append(v.resolvedUrl).append('\n');
            return sb.toString();
        }
    }

    private static final Pattern RES_PAT = Pattern.compile("RESOLUTION=(\\d+)x(\\d+)");
    private static final Pattern BW_PAT = Pattern.compile("(?:^|,)BANDWIDTH=(\\d+)");
    private static final Pattern AVG_BW_PAT = Pattern.compile("AVERAGE-BANDWIDTH=(\\d+)");
    private static final Pattern FPS_PAT = Pattern.compile("FRAME-RATE=([0-9.]+)");
    private static final Pattern CODECS_PAT = Pattern.compile("CODECS=\"([^\"]+)\"");
    private static final Pattern AUDIO_PAT = Pattern.compile("AUDIO=\"([^\"]+)\"");
    private static final Pattern URI_ATTR_PAT = Pattern.compile("URI=\"([^\"]+)\"");
    private static final Pattern SINGLE_TIER_URL_PAT = Pattern.compile("_(?:2160|1440|1080|720|576|480|360)p?(\\.m3u8(?:\\?.*)?)$", Pattern.CASE_INSENSITIVE);

    /**
     * Resolves an HLS URL on a background thread.
     * - If the URL is a single-tier sub-playlist (e.g. atv_1080p.m3u8 or nowtv_720p.m3u8),
     *   probes the sibling master playlist (atv.m3u8 / nowtv.m3u8) first to unlock all quality tiers.
     * - Returns variants sorted strictly from highest resolution/bitrate to lowest.
     */
    public static ResolvedPlaylist resolve(String channelUrl) {
        if (channelUrl == null || channelUrl.trim().isEmpty()) {
            return new ResolvedPlaylist("", "", Collections.emptyList(), Collections.emptyList());
        }

        // 1) If URL looks like a hardcoded single tier (e.g. *_1080p.m3u8 or *_720p.m3u8),
        //    try discovering its sibling master playlist first so user gets full quality control!
        Matcher sm = SINGLE_TIER_URL_PAT.matcher(channelUrl);
        if (sm.find()) {
            String candidateMaster = sm.replaceFirst("$1");
            if (!candidateMaster.equals(channelUrl)) {
                ResolvedPlaylist masterTry = fetchAndParse(channelUrl, candidateMaster, 2600);
                if (masterTry != null && !masterTry.variants.isEmpty()) {
                    return masterTry;
                }
            }
        }

        // 2) Fetch and parse the channel URL itself
        ResolvedPlaylist direct = fetchAndParse(channelUrl, channelUrl, 4500);
        if (direct != null) {
            return direct;
        }
        return new ResolvedPlaylist(channelUrl, channelUrl, Collections.emptyList(), Collections.emptyList());
    }

    /**
     * Picks the best variant index given user's preferred max target height.
     * targetHeight <= 0 means "MAX" (absolute highest quality — 4K / 1440p / 1080p+).
     */
    public static int pickBestVariantIndex(List<Variant> variants, int targetHeight) {
        if (variants == null || variants.isEmpty()) return -1;
        if (targetHeight <= 0) {
            return 0; // Variants are sorted highest -> lowest, so index 0 is max quality!
        }
        // Exact or closest <= targetHeight
        int bestUnder = -1;
        for (int i = 0; i < variants.size(); i++) {
            int h = variants.get(i).height;
            if (h > 0 && h <= targetHeight) {
                bestUnder = i;
                break; // First match is highest because list is descending
            }
        }
        if (bestUnder >= 0) return bestUnder;
        // If all variants are higher than targetHeight, pick the lowest available; otherwise highest
        return variants.size() - 1;
    }

    private static ResolvedPlaylist fetchAndParse(String originalUrl, String urlToFetch, int timeoutMs) {
        HttpURLConnection conn = null;
        try {
            URL current = new URL(urlToFetch);
            int redirects = 0;
            while (redirects < 4) {
                conn = (HttpURLConnection) current.openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setRequestProperty("User-Agent", USER_AGENT);
                conn.setRequestProperty("Accept", "*/*");
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (loc == null || loc.isEmpty()) return null;
                    current = new URL(current, loc);
                    redirects++;
                    continue;
                }
                if (code != 200) {
                    return null;
                }
                break;
            }
            if (conn == null) return null;

            String finalUrl = current.toString();
            List<String> lines = new ArrayList<>();
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            String line;
            int lineCount = 0;
            while ((line = br.readLine()) != null && lineCount < 400) {
                lines.add(line.trim());
                lineCount++;
            }
            br.close();

            boolean isMaster = false;
            for (String l : lines) {
                if (l.startsWith("#EXT-X-STREAM-INF:")) {
                    isMaster = true;
                    break;
                }
            }
            if (!isMaster) {
                return new ResolvedPlaylist(originalUrl, finalUrl, Collections.emptyList(), Collections.emptyList());
            }

            List<String> audioMediaLines = new ArrayList<>();
            List<Variant> parsed = new ArrayList<>();

            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i);
                if (l.startsWith("#EXT-X-MEDIA:") && l.contains("TYPE=AUDIO") && l.contains("URI=\"")) {
                    Matcher um = URI_ATTR_PAT.matcher(l);
                    if (um.find()) {
                        String relAudio = um.group(1);
                        String absAudio = resolveUrl(current, relAudio);
                        if (absAudio != null) {
                            String rewritten = l.substring(0, um.start(1)) + absAudio + l.substring(um.end(1));
                            audioMediaLines.add(rewritten);
                        }
                    }
                } else if (l.startsWith("#EXT-X-STREAM-INF:")) {
                    // Find next non-empty, non-comment line as variant URI
                    String variantRel = null;
                    for (int j = i + 1; j < lines.size(); j++) {
                        String next = lines.get(j);
                        if (next.isEmpty()) continue;
                        if (next.startsWith("#")) continue;
                        variantRel = next;
                        i = j;
                        break;
                    }
                    if (variantRel == null) continue;
                    String absUrl = resolveUrl(current, variantRel);
                    if (absUrl == null) continue;

                    int w = 0, h = 0;
                    Matcher rm = RES_PAT.matcher(l);
                    if (rm.find()) {
                        w = safeInt(rm.group(1));
                        h = safeInt(rm.group(2));
                    }
                    // Infer height from URL filename if RESOLUTION attribute omitted (e.g. stream_1080p.m3u8)
                    if (h == 0) {
                        h = inferHeightFromUrl(variantRel);
                        if (h > 0) w = Math.round(h * 16f / 9f);
                    }

                    long bw = 0;
                    Matcher bm = BW_PAT.matcher(l);
                    if (bm.find()) bw = safeLong(bm.group(1));
                    if (bw == 0) {
                        Matcher abm = AVG_BW_PAT.matcher(l);
                        if (abm.find()) bw = safeLong(abm.group(1));
                    }

                    float fps = 0f;
                    Matcher fm = FPS_PAT.matcher(l);
                    if (fm.find()) {
                        try { fps = Float.parseFloat(fm.group(1)); } catch (Throwable ignored) {}
                    }

                    String codecs = null;
                    Matcher cm = CODECS_PAT.matcher(l);
                    if (cm.find()) codecs = cm.group(1);

                    String audioGroup = null;
                    Matcher am = AUDIO_PAT.matcher(l);
                    if (am.find()) audioGroup = am.group(1);

                    // Skip audio-only I-frame or 0-pixel entries if there are video codecs/resolutions
                    if (h == 0 && codecs != null && !codecs.contains("avc") && !codecs.contains("hvc") && !codecs.contains("hev") && !codecs.contains("vp") && !codecs.contains("av01")) {
                        continue;
                    }

                    parsed.add(new Variant(w, h, bw, fps, codecs, audioGroup, absUrl, l));
                }
            }

            // Sort strictly highest quality first: height DESC -> bandwidth DESC -> fps DESC
            Collections.sort(parsed, (a, b) -> {
                int ch = Integer.compare(b.height, a.height);
                if (ch != 0) return ch;
                int cb = Long.compare(b.bandwidth, a.bandwidth);
                if (cb != 0) return cb;
                return Float.compare(b.frameRate, a.frameRate);
            });

            // Deduplicate near-identical resolutions (keep highest bitrate per height)
            Map<Integer, Variant> dedupByHeight = new LinkedHashMap<>();
            List<Variant> finalList = new ArrayList<>();
            for (Variant v : parsed) {
                if (v.height > 0) {
                    if (!dedupByHeight.containsKey(v.height)) {
                        dedupByHeight.put(v.height, v);
                        finalList.add(v);
                    }
                } else {
                    finalList.add(v);
                }
            }

            return new ResolvedPlaylist(originalUrl, finalUrl, finalList, audioMediaLines);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String resolveUrl(URL base, String rel) {
        try {
            return new URL(base, rel).toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int inferHeightFromUrl(String u) {
        if (u == null) return 0;
        String lower = u.toLowerCase(Locale.US);
        if (lower.contains("2160") || lower.contains("4k")) return 2160;
        if (lower.contains("1440")) return 1440;
        if (lower.contains("1080")) return 1080;
        if (lower.contains("720")) return 720;
        if (lower.contains("576")) return 576;
        if (lower.contains("480")) return 480;
        if (lower.contains("360")) return 360;
        return 0;
    }

    private static int safeInt(String s) {
        try { return Integer.parseInt(s); } catch (Throwable ignored) { return 0; }
    }

    private static long safeLong(String s) {
        try { return Long.parseLong(s); } catch (Throwable ignored) { return 0L; }
    }
}
