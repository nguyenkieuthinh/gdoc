package com.nguyen.docxview;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;

/**
 * Mot man hinh duy nhat: WebView hien giao dien trong assets, phan Java lo tai file,
 * doc docx va cac viec cua he thong (sao chep, chia se, mau thanh trang thai).
 */
public class MainActivity extends Activity {

    private static final String HOST = "docx.local";

    private WebView web;
    private DocxLoader loader;
    private SharedPreferences prefs;

    private volatile String latestId = "";
    private volatile String html = "";
    private volatile Map<String, byte[]> images = Collections.emptyMap();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loader = new DocxLoader(getCacheDir());
        prefs = getSharedPreferences("app", MODE_PRIVATE);

        web = new WebView(this);
        applyBars(prefs.getBoolean("dark", false));

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportZoom(false);
        settings.setTextZoom(100);

        web.setWebViewClient(new LocalClient());
        web.addJavascriptInterface(new Bridge(), "Native");
        setContentView(web);
        web.loadUrl("https://" + HOST + "/index.html");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.app ? app.back() : false", value -> {
            if (!"true".equals(value)) finish();
        });
    }

    @Override
    protected void onDestroy() {
        latestId = "";
        web.destroy();
        web = null;
        super.onDestroy();
    }

    private void applyBars(boolean dark) {
        int background = Color.parseColor(dark ? "#0A0A0A" : "#E6E6E6");
        Window window = getWindow();
        window.getDecorView().setBackgroundColor(background);
        web.setBackgroundColor(background);
        // Android 5 khong doi duoc bieu tuong sang mau toi, nen giu thanh mau den
        boolean darkIcons = !dark && Build.VERSION.SDK_INT >= 23;
        window.setStatusBarColor(dark || darkIcons ? background : Color.BLACK);
        boolean darkNav = !dark && Build.VERSION.SDK_INT >= 26;
        window.setNavigationBarColor(dark || darkNav ? background : Color.BLACK);
        int flags = 0;
        if (darkIcons) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (darkNav) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        window.getDecorView().setSystemUiVisibility(flags);
    }

    private boolean online() {
        ConnectivityManager manager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo info = manager == null ? null : manager.getActiveNetworkInfo();
        return info != null && info.isConnected();
    }

    /** Chay tren luong nen. */
    private void load(final String id, String link) {
        String code = "OK";
        DocxConverter.Result result = null;
        try {
            File file = loader.fetch(link, online());
            if (!id.equals(latestId)) return;
            result = DocxLoader.read(file);
        } catch (DocxLoader.LoadException e) {
            code = e.code;
        } catch (OutOfMemoryError e) {
            code = "TOO_BIG";
        } catch (RuntimeException e) {
            code = "NOT_DOCX";
        }
        final String outcome = code;
        final DocxConverter.Result document = result;
        runOnUiThread(() -> {
            // nguoi dung da bam Quay lai hoac mo link khac thi bo qua
            if (web == null || !id.equals(latestId)) return;
            if (document != null) {
                html = document.html;
                images = document.images;
            }
            web.evaluateJavascript("app.onResult('" + id + "','" + outcome + "')", null);
        });
    }

    /** Chi phuc vu file cua app va anh trong tai lieu; moi dia chi khac bi chan. */
    private class LocalClient extends WebViewClient {
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            String path = request.getUrl().getPath();
            if (HOST.equals(request.getUrl().getHost()) && path != null) {
                if (path.equals("/index.html")) return asset("index.html", "text/html");
                if (path.equals("/app.css")) return asset("app.css", "text/css");
                if (path.equals("/app.js")) return asset("app.js", "application/javascript");
                if (path.startsWith("/img/")) {
                    String name = path.substring("/img/".length());
                    byte[] data = images.get(name);
                    if (data != null) {
                        return new WebResourceResponse(DocxConverter.imageType(name), null,
                                new ByteArrayInputStream(data));
                    }
                }
            }
            return notFound();
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return true;
        }

        private WebResourceResponse asset(String name, String type) {
            try {
                InputStream in = getAssets().open(name);
                return new WebResourceResponse(type, "utf-8", in);
            } catch (IOException e) {
                return notFound();
            }
        }

        private WebResourceResponse notFound() {
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                    Collections.<String, String>emptyMap(), new ByteArrayInputStream(new byte[0]));
        }
    }

    /** Cac ham ma app.js goi duoc qua doi tuong Native. */
    private class Bridge {
        @JavascriptInterface
        public void open(final String id, final String link) {
            if (!id.matches("\\d+")) return;
            latestId = id;
            new Thread(() -> load(id, link)).start();
        }

        @JavascriptInterface
        public String takeHtml(String id) {
            if (!id.equals(latestId)) return "";
            String value = html;
            html = "";
            return value;
        }

        @JavascriptInterface
        public void cancel() {
            latestId = "";
        }

        @JavascriptInterface
        public void copy(final String text) {
            runOnUiThread(() -> {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("link", text));
            });
        }

        @JavascriptInterface
        public void share(final String title, final String link) {
            runOnUiThread(() -> {
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_SUBJECT, title);
                send.putExtra(Intent.EXTRA_TEXT, link);
                startActivity(Intent.createChooser(send, title));
            });
        }

        @JavascriptInterface
        public void setBars(final boolean dark) {
            prefs.edit().putBoolean("dark", dark).apply();
            runOnUiThread(() -> {
                if (web != null) applyBars(dark);
            });
        }

        @JavascriptInterface
        public void forget(String link) {
            loader.forget(link);
        }

        @JavascriptInterface
        public void forgetAll() {
            loader.forgetAll();
        }

        @JavascriptInterface
        public String locale() {
            return Locale.getDefault().getLanguage();
        }
    }
}
