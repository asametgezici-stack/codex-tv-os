package com.custom.miboxlauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Two-stage persistent singleton inline YouTube preview player:
 *  Stage 1 (350ms silent preload): Buffers video muted & invisible behind the crisp Full-HD cover.
 *  Stage 2 (2000ms dwell complete): Unmutes audio + crossfades live video right into the card window.
 */
public class YouTubeInlinePreviewHost {

    private final Context ctx;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private PreviewFrame hostContainer;
    private WebView webView;
    private TextView statusBadge;

    private Runnable pendingLaunch;
    private String activeVideoId;
    private boolean shellLoaded = false;
    private boolean playerReadyPlaying = false;
    private boolean allowVisibleAndAudio = false;
    private boolean playbackVisible = false;
    private long activeToken = 0L;

    private class PreviewFrame extends FrameLayout {
        PreviewFrame(Context c) {
            super(c);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (ev != null && ev.getAction() == MotionEvent.ACTION_UP && pendingLaunch != null) {
                pendingLaunch.run();
                return true;
            }
            return ev != null && ev.getAction() != MotionEvent.ACTION_HOVER_MOVE;
        }
    }

    public YouTubeInlinePreviewHost(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public void warmUp() {
        mainHandler.post(this::ensureShellLoaded);
    }

    private void ensureViews() {
        if (hostContainer != null) return;

        hostContainer = new PreviewFrame(ctx);
        hostContainer.setBackgroundColor(Color.TRANSPARENT);
        hostContainer.setFocusable(false);
        hostContainer.setFocusableInTouchMode(false);
        hostContainer.setClickable(false);
        hostContainer.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

        webView = new WebView(ctx);
        webView.setBackgroundColor(Color.BLACK);
        webView.setLayerType(ViewGroup.LAYER_TYPE_HARDWARE, null);
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
        webView.setClickable(false);
        webView.setLongClickable(false);
        webView.setAlpha(0f);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        try {
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        } catch (Throwable ignored) {}

        webView.addJavascriptInterface(new JsBridge(), "CodexYtBridge");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                try { request.grant(request.getResources()); } catch (Throwable ignored) {}
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage cm) {
                if (cm != null && cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    Log.w("CodexYtPreview", "JS_CONSOLE_ERR: " + cm.message());
                }
                return super.onConsoleMessage(cm);
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                shellLoaded = true;
                Log.d("CodexYtPreview", "SHELL_LOADED activeVideo=" + activeVideoId);
                if (activeVideoId != null && webView != null) {
                    String safeId = activeVideoId.replaceAll("[^A-Za-z0-9_-]", "");
                    webView.evaluateJavascript("if(window.codexPlay)codexPlay('" + safeId + "');", null);
                }
            }
        });

        hostContainer.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        statusBadge = new TextView(ctx);
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 7.5f);
        statusBadge.setTextColor(0xFFF3F1EC);
        statusBadge.setPadding(dp(7), dp(2.5f), dp(7), dp(2.5f));
        GradientDrawable sbBg = new GradientDrawable();
        sbBg.setColor(0xCC0D0E12);
        sbBg.setCornerRadius(dp(4));
        sbBg.setStroke(dp(1), 0x33FFFFFF);
        statusBadge.setBackground(sbBg);
        statusBadge.setVisibility(FrameLayout.GONE);
        FrameLayout.LayoutParams sbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        sbLp.setMargins(0, dp(6), dp(6), 0);
        hostContainer.addView(statusBadge, sbLp);
    }

    private void ensureShellLoaded() {
        ensureViews();
        if (!shellLoaded && webView != null) {
            webView.onResume();
            webView.loadDataWithBaseURL("https://com.custom.miboxlauncher/",
                    buildPersistentShellHtml(), "text/html", "UTF-8", null);
        }
    }

    /** Stage 1: Silently attaches & pre-buffers video muted behind HD cover (zero loading spinner). */
    public void preloadMuted(FrameLayout targetBox, String videoId, Runnable onCardClick) {
        if (targetBox == null || videoId == null || videoId.isEmpty()) return;
        Log.d("CodexYtPreview", "preloadMuted START videoId=" + videoId + " shellLoaded=" + shellLoaded);
        stopPreview();
        ensureViews();

        activeToken++;
        activeVideoId = videoId;
        pendingLaunch = onCardClick;
        playerReadyPlaying = false;
        allowVisibleAndAudio = false;
        playbackVisible = false;

        detachHost();
        webView.setAlpha(0f);
        statusBadge.setVisibility(FrameLayout.GONE);

        targetBox.addView(hostContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        webView.onResume();
        if (!shellLoaded) {
            webView.loadDataWithBaseURL("https://com.custom.miboxlauncher/",
                    buildPersistentShellHtml(), "text/html", "UTF-8", null);
        } else {
            String safeId = videoId.replaceAll("[^A-Za-z0-9_-]", "");
            webView.evaluateJavascript("if(window.codexPlay)codexPlay('" + safeId + "');", null);
        }
    }

    /** Stage 2: Unmutes audio & reveals live video cleanly once 2s dwell completes. */
    public void revealWithAudio(boolean tr) {
        if (activeVideoId == null) return;
        allowVisibleAndAudio = true;
        Log.d("CodexYtPreview", "revealWithAudio called readyPlaying=" + playerReadyPlaying + " videoId=" + activeVideoId);

        if (webView != null) {
            webView.evaluateJavascript("if(window.codexUnmute)codexUnmute();", null);
        }
        if (playerReadyPlaying) {
            showLiveVideo(tr);
        }
    }

    public void stopPreview() {
        boolean wasActive = (activeVideoId != null);
        activeToken++;
        activeVideoId = null;
        pendingLaunch = null;
        playerReadyPlaying = false;
        allowVisibleAndAudio = false;
        playbackVisible = false;
        if (webView != null && wasActive) {
            try {
                webView.evaluateJavascript("if(window.codexStop)codexStop();", null);
            } catch (Throwable ignored) {}
            webView.setAlpha(0f);
        }
        if (statusBadge != null) statusBadge.setVisibility(FrameLayout.GONE);
        detachHost();
    }

    public void destroy() {
        stopPreview();
        shellLoaded = false;
        if (webView != null) {
            try {
                webView.loadUrl("about:blank");
                webView.destroy();
            } catch (Throwable ignored) {}
            webView = null;
        }
        hostContainer = null;
    }

    private void detachHost() {
        if (hostContainer != null) {
            ViewParent p = hostContainer.getParent();
            if (p instanceof ViewGroup) {
                ((ViewGroup) p).removeView(hostContainer);
            }
        }
    }

    private void showLiveVideo(boolean tr) {
        if (playbackVisible || webView == null || activeVideoId == null) return;
        playbackVisible = true;
        webView.animate().alpha(1f).setDuration(240).start();
        if (statusBadge != null) {
            statusBadge.setText(tr ? "● SESLİ  •  OK: BÜYÜT" : "● AUDIO  •  OK: OPEN");
            statusBadge.setVisibility(FrameLayout.VISIBLE);
        }
    }

    private String buildPersistentShellHtml() {
        return "<!DOCTYPE html><html><head>"
            + "<meta charset='utf-8'>"
            + "<meta name='referrer' content='strict-origin-when-cross-origin'>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no'>"
            + "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}"
            + "#player{width:220%;height:220%;transform:scale(0.4545);transform-origin:0 0;border:0;display:block;}</style>"
            + "</head><body><div id='player'></div>"
            + "<script src='https://www.youtube.com/iframe_api'></script>"
            + "<script>"
            + "var p=null,pendingId='',apiReady=false,playerReady=false,wantsAudio=false;"
            + "function ensurePlayer(vid){"
            + "  if(p && playerReady && typeof p.loadVideoById==='function'){"
            + "    try{p.mute();p.loadVideoById({videoId:vid,suggestedQuality:'hd720'});}catch(e){}"
            + "    return;"
            + "  }"
            + "  if(!apiReady || p){pendingId=vid;return;}"
            + "  p = new YT.Player('player', {"
            + "    videoId: vid,"
            + "    width:'100%',height:'100%',"
            + "    playerVars:{autoplay:1,mute:1,controls:0,fs:0,disablekb:1,modestbranding:1,rel:0,playsinline:1,iv_load_policy:3,origin:'https://com.custom.miboxlauncher'},"
            + "    events:{"
            + "      'onReady':function(e){playerReady=true;try{e.target.mute();if(pendingId && pendingId!==vid){e.target.loadVideoById(pendingId);}else{e.target.playVideo();}}catch(x){}},"
            + "      'onStateChange':function(e){"
            + "        if(e.data===1){"
            + "          if(wantsAudio){try{e.target.unMute();e.target.setVolume(100);}catch(x){}}"
            + "          if(window.CodexYtBridge){window.CodexYtBridge.onPlaying(pendingId||'');}"
            + "        }"
            + "      },"
            + "      'onError':function(e){if(window.CodexYtBridge){window.CodexYtBridge.onError(e.data);}}"
            + "    }"
            + "  });"
            + "}"
            + "function onYouTubeIframeAPIReady(){apiReady=true;if(pendingId){ensurePlayer(pendingId);}}"
            + "function codexPlay(vid){wantsAudio=false;pendingId=vid;ensurePlayer(vid);}"
            + "function codexUnmute(){wantsAudio=true;if(p&&playerReady){try{p.unMute();p.setVolume(100);if(p.getPlayerState()!==1)p.playVideo();}catch(e){}}}"
            + "function codexStop(){wantsAudio=false;pendingId='';if(p&&playerReady&&typeof p.stopVideo==='function'){try{p.mute();p.stopVideo();}catch(e){}}}"
            + "</script></body></html>";
    }

    private class JsBridge {
        @JavascriptInterface
        public void onPlaying(String vid) {
            Log.d("CodexYtPreview", "PLAYING videoId=" + activeVideoId + " allowAudio=" + allowVisibleAndAudio);
            final long token = activeToken;
            mainHandler.post(() -> {
                if (token == activeToken && activeVideoId != null) {
                    playerReadyPlaying = true;
                    if (allowVisibleAndAudio) {
                        if (webView != null) {
                            webView.evaluateJavascript("if(window.codexUnmute)codexUnmute();", null);
                        }
                        showLiveVideo(CodexI18n.isTr(ctx));
                    }
                }
            });
        }

        @JavascriptInterface
        public void onError(int code) {
            Log.w("CodexYtPreview", "EMBED_ERROR code=" + code + " videoId=" + activeVideoId);
            final long token = activeToken;
            mainHandler.post(() -> {
                if (token == activeToken) {
                    stopPreview();
                }
            });
        }
    }

    private int dp(float v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }
}
