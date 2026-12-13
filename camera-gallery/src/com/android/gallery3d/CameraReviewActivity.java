package com.android.gallery3d;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.util.Log;
import android.widget.Toast;

/** Translate the stock camera's review intent without accessing or copying media. */
public final class CameraReviewActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Uri uri = getIntent().getData();
        if (uri == null || !"content".equals(uri.getScheme())
                || !"media".equals(uri.getAuthority())) {
            finish();
            return;
        }
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        // Google Photos does not implement the OEM restricted lockscreen album.
        // Require unlock before allowing it to display the user's library.
        if (keyguard != null && keyguard.isDeviceLocked()) {
            keyguard.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { openPhoto(); }
                @Override public void onDismissCancelled() { finish(); }
                @Override public void onDismissError() { finish(); }
            });
        } else {
            openPhoto();
        }
    }

    private void openPhoto() {
        Intent source = getIntent();
        String type = source.getType();
        if (type == null || (!type.startsWith("image/") && !type.startsWith("video/"))) {
            finish();
            return;
        }
        Intent review = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(source.getData(), type)
                .setPackage("com.google.android.apps.photos")
                .addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT);
        review.setClipData(ClipData.newRawUri("Camera photo", source.getData()));
        // Forward only the read grant supplied by the camera, never add write access.
        if ((source.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
                && checkUriPermission(source.getData(), Process.myPid(), Process.myUid(),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED) {
            review.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        try {
            startActivity(review);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Log.w("HonorCameraGallery", "Google Photos review failed", unavailable);
            Toast.makeText(this, "Unable to open Google Photos", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
