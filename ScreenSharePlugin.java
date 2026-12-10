package com.sjs500.meet;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;

import androidx.activity.result.ActivityResult;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "ScreenShare")
public class ScreenSharePlugin extends Plugin {

    @PluginMethod
    public void start(PluginCall call) {
        MediaProjectionManager mpm = (MediaProjectionManager)
            getContext().getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (mpm == null) {
            call.reject("MediaProjection unavailable on this device");
            return;
        }
        ScreenShareService.setFrameListener((b64, width, height) -> {
            JSObject ret = new JSObject();
            ret.put("data", "data:image/jpeg;base64," + b64);
            ret.put("width", width);
            ret.put("height", height);
            notifyListeners("frame", ret);
        });
        Intent intent = mpm.createScreenCaptureIntent();
        startActivityForResult(call, intent, "handleCaptureResult");
    }

    @ActivityCallback
    private void handleCaptureResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            call.reject("Screen share permission cancelled");
            return;
        }
        Intent svc = new Intent(getContext(), ScreenShareService.class);
        svc.putExtra(ScreenShareService.EXTRA_RESULT_CODE, result.getResultCode());
        svc.putExtra(ScreenShareService.EXTRA_DATA, result.getData());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getContext().startForegroundService(svc);
        } else {
            getContext().startService(svc);
        }
        JSObject ok = new JSObject();
        ok.put("started", true);
        call.resolve(ok);
    }

    @PluginMethod
    public void stop(PluginCall call) {
        ScreenShareService.setFrameListener(null);
        Intent svc = new Intent(getContext(), ScreenShareService.class);
        getContext().stopService(svc);
        JSObject ok = new JSObject();
        ok.put("stopped", true);
        call.resolve(ok);
    }
}
