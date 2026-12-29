package com.medlens.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Insets;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity implements TextToSpeech.OnInitListener {

    private static final int REQ_LOCATION = 1001;
    private static final int REQ_SPEECH = 1002;
    private static final int REQ_CAMERA_PERM = 1003;
    private static final int REQ_CAMERA_CAPTURE = 1004;
    private static final int REQ_GALLERY_PICK = 1005;
    private static final int REQ_NOTIF_PERM = 1006;
    private static final int REQ_RX_CAMERA = 1007;
    private static final int REQ_RX_GALLERY = 1008;

    private static final int BG_COLOR = 0xFF020617;

    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private TextRecognizer textRecognizer;

    private String pendingGeoOrigin;
    private GeolocationPermissions.Callback pendingGeoCallback;
    private Uri pendingScanPhotoUri;
    private Uri pendingRxPhotoUri;
    private boolean pendingCameraForRx = false;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG_COLOR);

        webView = new WebView(this);
        webView.setBackgroundColor(BG_COLOR);
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        root.setOnApplyWindowInsetsListener((view, insets) -> {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime()
                    );
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                } else {
                    view.setPadding(
                            insets.getSystemWindowInsetLeft(),
                            insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom()
                    );
                }
            } catch (Throwable ignored) {}
            return insets;
        });

        setContentView(root);
        configureSystemBars();

        try {
            tts = new TextToSpeech(this, this);
        } catch (Throwable ignored) {
            tts = null;
        }

        try {
            textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        } catch (Throwable ignored) {
            textRecognizer = null;
        }

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setGeolocationEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        webView.addJavascriptInterface(new AndroidBridge(), "MedLensAndroid");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return false;
                String scheme = uri.getScheme();
                if ("tel".equalsIgnoreCase(scheme)) {
                    openIntent(new Intent(Intent.ACTION_DIAL, uri));
                    return true;
                }
                if ("mailto".equalsIgnoreCase(scheme) || "sms".equalsIgnoreCase(scheme) || "geo".equalsIgnoreCase(scheme)) {
                    openIntent(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                if (("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) && request.isForMainFrame()) {
                    openIntent(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectNativeBridges();
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (hasLocationPermission()) {
                    callback.invoke(origin, true, false);
                } else {
                    pendingGeoOrigin = origin;
                    pendingGeoCallback = callback;
                    requestPermissions(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    }, REQ_LOCATION);
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.grant(request.getResources());
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl("file:///android_asset/index.html");
        }
    }

    private void configureSystemBars() {
        try {
            Window window = getWindow();
            if (window == null) return;
            window.getDecorView();
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.setStatusBarColor(BG_COLOR);
                window.setNavigationBarColor(BG_COLOR);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false);
                WindowInsetsController ctrl = window.getInsetsController();
                if (ctrl != null) {
                    ctrl.setSystemBarsAppearance(0,
                            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void injectNativeBridges() {
        String js = "(function(){"
                + "if (window.__medlensNativeWired) return;"
                + "window.__medlensNativeWired = true;"
                + "window.print = function(){ try { MedLensAndroid.printSlip(); } catch(e){} };"
                + "window.SpeechSynthesisUtterance = function(text){ this.text = text || ''; this.lang = 'en-IN'; };"
                + "window.speechSynthesis = {"
                + "  cancel: function(){ try { MedLensAndroid.stopSpeak(); } catch(e){} },"
                + "  speak: function(u){ try { MedLensAndroid.speak(String(u.text || ''), String(u.lang || 'en-IN')); } catch(e){} }"
                + "};"
                + "window.__activeSpeechRec = null;"
                + "window.__onNativeSpeechResult = function(text){"
                + "  var r = window.__activeSpeechRec;"
                + "  if (r && typeof r.onresult === 'function') {"
                + "    r.onresult({ results: [[{ transcript: text }]] });"
                + "  }"
                + "  if (r && typeof r.onend === 'function') { r.onend(); }"
                + "  window.__activeSpeechRec = null;"
                + "};"
                + "window.__onNativeSpeechEnd = function(){"
                + "  var r = window.__activeSpeechRec;"
                + "  if (r && typeof r.onend === 'function') { r.onend(); }"
                + "  window.__activeSpeechRec = null;"
                + "};"
                + "var NativeSR = function(){ this.lang = 'en-IN'; };"
                + "NativeSR.prototype.start = function(){"
                + "  window.__activeSpeechRec = this;"
                + "  try { MedLensAndroid.startVoiceSearch(this.lang || 'en-IN'); }"
                + "  catch(e){ if (this.onerror) this.onerror(e); if (this.onend) this.onend(); }"
                + "};"
                + "window.SpeechRecognition = NativeSR;"
                + "window.webkitSpeechRecognition = NativeSR;"
                + "})();";
        webView.evaluateJavascript(js, null);
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
        }
    }

    private void launchCameraCapture(boolean forRx) {
        try {
            File scanDir = new File(getCacheDir(), "scans");
            if (!scanDir.exists()) scanDir.mkdirs();
            String prefix = forRx ? "rx_tmp_" : "strip_tmp_";
            File photoFile = new File(scanDir, prefix + System.currentTimeMillis() + ".jpg");
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);

            if (forRx) pendingRxPhotoUri = uri;
            else pendingScanPhotoUri = uri;

            Intent camIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            camIntent.putExtra(MediaStore.EXTRA_OUTPUT, uri);
            camIntent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(camIntent, forRx ? REQ_RX_CAMERA : REQ_CAMERA_CAPTURE);
        } catch (Throwable e) {
            if (forRx) notifyRxError("Unable to open camera.");
            else notifyOcrError("Unable to open camera on this device.");
        }
    }

    private void launchGalleryPick(boolean forRx) {
        try {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            String title = forRx ? "Select Prescription Photo" : "Select Medicine Strip Photo";
            startActivityForResult(Intent.createChooser(pick, title), forRx ? REQ_RX_GALLERY : REQ_GALLERY_PICK);
        } catch (Throwable e) {
            if (forRx) notifyRxError("Unable to open image gallery.");
            else notifyOcrError("Unable to open image gallery.");
        }
    }

    private String savePersistentPhoto(Uri srcUri, String prefix) {
        try {
            int rotation = 0;
            try (InputStream exifIn = getContentResolver().openInputStream(srcUri)) {
                if (exifIn != null) {
                    ExifInterface exif = new ExifInterface(exifIn);
                    int orient = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                    if (orient == ExifInterface.ORIENTATION_ROTATE_90) rotation = 90;
                    else if (orient == ExifInterface.ORIENTATION_ROTATE_180) rotation = 180;
                    else if (orient == ExifInterface.ORIENTATION_ROTATE_270) rotation = 270;
                }
            } catch (Throwable ignored) {}

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(srcUri)) {
                if (in == null) return "";
                BitmapFactory.decodeStream(in, null, bounds);
            }

            int maxDim = 1440;
            int sample = 1;
            int w = bounds.outWidth;
            int h = bounds.outHeight;
            while ((w / sample) > maxDim * 2 || (h / sample) > maxDim * 2) {
                sample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in2 = getContentResolver().openInputStream(srcUri)) {
                if (in2 == null) return "";
                bmp = BitmapFactory.decodeStream(in2, null, opts);
            }
            if (bmp == null) return "";

            int bw = bmp.getWidth();
            int bh = bmp.getHeight();
            float scale = Math.min(1f, Math.min((float) maxDim / bw, (float) maxDim / bh));
            if (scale < 1f || rotation != 0) {
                Matrix m = new Matrix();
                if (scale < 1f) m.postScale(scale, scale);
                if (rotation != 0) m.postRotate(rotation);
                Bitmap transformed = Bitmap.createBitmap(bmp, 0, 0, bw, bh, m, true);
                if (transformed != bmp) bmp.recycle();
                bmp = transformed;
            }

            File dir = new File(getFilesDir(), "medlens_photos");
            if (!dir.exists()) dir.mkdirs();
            File outFile = new File(dir, prefix + "_" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos);
            }
            bmp.recycle();
            return Uri.fromFile(outFile).toString();
        } catch (Throwable e) {
            return "";
        }
    }

    private void runOcrOnUri(Uri imageUri) {
        final String savedPhotoUri = savePersistentPhoto(imageUri, "strip");
        if (textRecognizer == null) {
            try {
                textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            } catch (Throwable e) {
                sendOcrFallbackWithPhoto(savedPhotoUri, "OCR engine initializing. Photo saved — enter details below.");
                return;
            }
        }
        try {
            InputImage image = InputImage.fromFilePath(this, imageUri);
            textRecognizer.process(image)
                    .addOnSuccessListener(result -> {
                        try {
                            JSONObject payload = new JSONObject();
                            payload.put("fullText", result.getText() != null ? result.getText() : "");
                            payload.put("photoUri", savedPhotoUri);
                            JSONArray lines = new JSONArray();
                            for (Text.TextBlock block : result.getTextBlocks()) {
                                for (Text.Line line : block.getLines()) {
                                    String t = line.getText();
                                    if (t != null && !t.trim().isEmpty()) {
                                        lines.put(t.trim());
                                    }
                                }
                            }
                            payload.put("lines", lines);
                            String jsArg = JSONObject.quote(payload.toString());
                            runOnUiThread(() -> webView.evaluateJavascript(
                                    "window.__onNativeOcrResult && window.__onNativeOcrResult(" + jsArg + ");", null));
                        } catch (Throwable e) {
                            sendOcrFallbackWithPhoto(savedPhotoUri, "Photo saved, but could not parse text. Fill details below.");
                        }
                    })
                    .addOnFailureListener(e -> {
                        String msg = (e != null && e.getMessage() != null)
                                ? e.getMessage()
                                : "Photo saved. OCR model needs brief internet once via Play Services — you can still fill details below.";
                        sendOcrFallbackWithPhoto(savedPhotoUri, msg);
                    });
        } catch (Throwable e) {
            sendOcrFallbackWithPhoto(savedPhotoUri, "Photo saved, but OCR could not read text. Fill details below.");
        }
    }

    private void sendOcrFallbackWithPhoto(String savedPhotoUri, String warning) {
        try {
            JSONObject payload = new JSONObject();
            payload.put("fullText", "");
            payload.put("photoUri", savedPhotoUri);
            payload.put("lines", new JSONArray());
            payload.put("warning", warning);
            String jsArg = JSONObject.quote(payload.toString());
            runOnUiThread(() -> webView.evaluateJavascript(
                    "window.__onNativeOcrResult && window.__onNativeOcrResult(" + jsArg + ");", null));
        } catch (Throwable e) {
            notifyOcrError(warning);
        }
    }

    private void notifyOcrError(String msg) {
        String jsArg = JSONObject.quote(msg != null ? msg : "Scan failed");
        runOnUiThread(() -> webView.evaluateJavascript(
                "window.__onNativeOcrError && window.__onNativeOcrError(" + jsArg + ");", null));
    }

    private void notifyRxError(String msg) {
        String jsArg = JSONObject.quote(msg != null ? msg : "Failed to attach prescription photo");
        runOnUiThread(() -> webView.evaluateJavascript(
                "window.__onNativeRxError && window.__onNativeRxError(" + jsArg + ");", null));
    }

    private void openIntent(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No app available to handle this action", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION && pendingGeoCallback != null) {
            boolean granted = false;
            for (int r : grantResults) {
                if (r == PackageManager.PERMISSION_GRANTED) {
                    granted = true;
                    break;
                }
            }
            pendingGeoCallback.invoke(pendingGeoOrigin, granted, false);
            pendingGeoCallback = null;
            pendingGeoOrigin = null;
        } else if (requestCode == REQ_CAMERA_PERM) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                launchCameraCapture(pendingCameraForRx);
            } else {
                if (pendingCameraForRx) notifyRxError("Camera permission denied. Try Gallery instead.");
                else notifyOcrError("Camera permission denied. You can still pick a photo from Gallery.");
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SPEECH) {
            if (resultCode == RESULT_OK && data != null) {
                ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (matches != null && !matches.isEmpty()) {
                    String jsArg = JSONObject.quote(matches.get(0));
                    webView.evaluateJavascript("window.__onNativeSpeechResult && window.__onNativeSpeechResult(" + jsArg + ");", null);
                    return;
                }
            }
            webView.evaluateJavascript("window.__onNativeSpeechEnd && window.__onNativeSpeechEnd();", null);
        } else if (requestCode == REQ_CAMERA_CAPTURE) {
            if (resultCode == RESULT_OK && pendingScanPhotoUri != null) {
                runOcrOnUri(pendingScanPhotoUri);
            } else {
                webView.evaluateJavascript("window.__onNativeOcrCancel && window.__onNativeOcrCancel();", null);
            }
        } else if (requestCode == REQ_GALLERY_PICK) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                runOcrOnUri(data.getData());
            } else {
                webView.evaluateJavascript("window.__onNativeOcrCancel && window.__onNativeOcrCancel();", null);
            }
        } else if (requestCode == REQ_RX_CAMERA) {
            if (resultCode == RESULT_OK && pendingRxPhotoUri != null) {
                String saved = savePersistentPhoto(pendingRxPhotoUri, "rx");
                if (!saved.isEmpty()) {
                    String jsArg = JSONObject.quote(saved);
                    webView.evaluateJavascript("window.__onNativeRxPhoto && window.__onNativeRxPhoto(" + jsArg + ");", null);
                } else {
                    notifyRxError("Could not save prescription photo.");
                }
            }
        } else if (requestCode == REQ_RX_GALLERY) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                String saved = savePersistentPhoto(data.getData(), "rx");
                if (!saved.isEmpty()) {
                    String jsArg = JSONObject.quote(saved);
                    webView.evaluateJavascript("window.__onNativeRxPhoto && window.__onNativeRxPhoto(" + jsArg + ");", null);
                } else {
                    notifyRxError("Could not save prescription photo.");
                }
            }
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true;
            tts.setLanguage(new Locale("en", "IN"));
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null) {
            webView.evaluateJavascript(
                    "(function(){"
                            + "var modals = ['photoViewerModal','recordModal','scanModal','reminderModal','detailModal'];"
                            + "for (var i = 0; i < modals.length; i++) {"
                            + "  var m = document.getElementById(modals[i]);"
                            + "  if (m && m.classList.contains('open')) { m.classList.remove('open'); return 'handled'; }"
                            + "}"
                            + "var dd = document.getElementById('searchDropdown');"
                            + "if (dd && dd.classList.contains('open')) { dd.classList.remove('open'); return 'handled'; }"
                            + "var medsTab = document.getElementById('tab-meds');"
                            + "if (medsTab && !medsTab.classList.contains('active')) {"
                            + "  var b = document.querySelector('.nav-btn[data-tab=\"meds\"]');"
                            + "  if (b) { b.click(); return 'handled'; }"
                            + "}"
                            + "return 'exit';"
                            + "})();",
                    value -> {
                        if (!"\"handled\"".equals(value)) {
                            finish();
                        }
                    }
            );
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
    }

    @Override
    protected void onDestroy() {
        try {
            if (textRecognizer != null) textRecognizer.close();
        } catch (Throwable ignored) {}
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }

    private class AndroidBridge {
        @JavascriptInterface
        public void printSlip() {
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                if (pm != null && webView != null) {
                    PrintDocumentAdapter adapter = webView.createPrintDocumentAdapter("MedLens_Pharmacy_Slip");
                    pm.print("MedLens Pharmacy Slip", adapter, new PrintAttributes.Builder().build());
                }
            });
        }

        @JavascriptInterface
        public void speak(String text, String langTag) {
            runOnUiThread(() -> {
                if (tts != null && ttsReady) {
                    Locale loc = (langTag != null && langTag.startsWith("hi"))
                            ? new Locale("hi", "IN")
                            : new Locale("en", "IN");
                    tts.setLanguage(loc);
                    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medlens_tts");
                }
            });
        }

        @JavascriptInterface
        public void stopSpeak() {
            runOnUiThread(() -> {
                if (tts != null) tts.stop();
            });
        }

        @JavascriptInterface
        public void startVoiceSearch(String langTag) {
            runOnUiThread(() -> {
                Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, (langTag != null && !langTag.isEmpty()) ? langTag : "en-IN");
                intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak medicine brand, salt, or use");
                try {
                    startActivityForResult(intent, REQ_SPEECH);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, "Voice search not available on this device", Toast.LENGTH_SHORT).show();
                    webView.evaluateJavascript("window.__onNativeSpeechEnd && window.__onNativeSpeechEnd();", null);
                }
            });
        }

        @JavascriptInterface
        public void startStripScan(boolean fromGallery) {
            runOnUiThread(() -> {
                if (fromGallery) {
                    launchGalleryPick(false);
                    return;
                }
                pendingCameraForRx = false;
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    launchCameraCapture(false);
                } else {
                    requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERM);
                }
            });
        }

        @JavascriptInterface
        public void capturePrescriptionPhoto(boolean fromGallery) {
            runOnUiThread(() -> {
                if (fromGallery) {
                    launchGalleryPick(true);
                    return;
                }
                pendingCameraForRx = true;
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    launchCameraCapture(true);
                } else {
                    requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA_PERM);
                }
            });
        }

        @JavascriptInterface
        public void deletePhotoFile(String fileUri) {
            runOnUiThread(() -> {
                try {
                    if (fileUri == null || !fileUri.startsWith("file://")) return;
                    File target = new File(Uri.parse(fileUri).getPath());
                    File allowedDir = new File(getFilesDir(), "medlens_photos");
                    if (target.getCanonicalPath().startsWith(allowedDir.getCanonicalPath()) && target.exists()) {
                        target.delete();
                    }
                } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void shareText(String text, boolean preferWhatsApp) {
            runOnUiThread(() -> {
                Intent base = new Intent(Intent.ACTION_SEND);
                base.setType("text/plain");
                base.putExtra(Intent.EXTRA_TEXT, text);
                if (preferWhatsApp) {
                    String[] pkgs = new String[]{"com.whatsapp", "com.whatsapp.w4b"};
                    for (String pkg : pkgs) {
                        try {
                            Intent wa = new Intent(base);
                            wa.setPackage(pkg);
                            startActivity(wa);
                            return;
                        } catch (ActivityNotFoundException ignored) {}
                    }
                }
                openIntent(Intent.createChooser(base, "Share MedLens Pharmacy Slip"));
            });
        }

        @JavascriptInterface
        public void scheduleReminder(String key, String title, String body, int hour, int minute) {
            runOnUiThread(() -> {
                ensureNotificationPermission();
                ReminderScheduler.schedule(MainActivity.this, key, title, body, hour, minute);
            });
        }

        @JavascriptInterface
        public void scheduleExpiryAlert(String key, String title, String body, long triggerAtMillis) {
            runOnUiThread(() -> {
                ensureNotificationPermission();
                ReminderScheduler.scheduleOneShot(MainActivity.this, key, title, body, triggerAtMillis);
            });
        }

        @JavascriptInterface
        public void cancelReminder(String key) {
            runOnUiThread(() -> ReminderScheduler.cancel(MainActivity.this, key));
        }
    }
}
