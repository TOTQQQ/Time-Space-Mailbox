package com.timespace.mailbox;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import com.timespace.mailbox.databinding.ActivityAvatarCropBinding;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** 头像裁剪页：输出 512×512 JPEG 供上传。 */
public final class AvatarCropActivity extends Activity {
    static final String EXTRA_URI = "uri";
    static final String EXTRA_OUTPUT = "output";
    private ActivityAvatarCropBinding binding;
    private Bitmap source;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityAvatarCropBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.cancel.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });
        binding.use.setOnClickListener(v -> crop());
        Uri uri = getIntent().getParcelableExtra(EXTRA_URI);
        if (uri == null) {
            finish();
            return;
        }
        try {
            source = decode(uri);
            binding.cropper.setBitmap(source);
        } catch (IOException e) {
            finish();
        }
    }

    private Bitmap decode(Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(input, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("无法读取图片");
        options.inSampleSize = 1;
        int edge = Math.max(options.outWidth, options.outHeight);
        while (edge / options.inSampleSize > 1440) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap decoded;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            decoded = BitmapFactory.decodeStream(input, null, options);
        }
        if (decoded == null) throw new IOException("无法解码图片");
        int degrees = ComposePhoto.rotation(getContentResolver(), uri);
        if (degrees == 0) return decoded;
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        Bitmap rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), matrix, true);
        if (rotated != decoded) decoded.recycle();
        return rotated;
    }

    private void crop() {
        if (source == null) return;
        android.graphics.Rect rect = binding.cropper.cropRect();
        int side = Math.min(rect.width(), rect.height());
        if (side <= 0) {
            setResult(RESULT_CANCELED);
            finish();
            return;
        }
        Bitmap square = Bitmap.createBitmap(source, rect.left, rect.top, side, side);
        Bitmap scaled = Bitmap.createScaledBitmap(square, 512, 512, true);
        if (scaled != square) square.recycle();
        File output = new File(getCacheDir(), "avatar_" + System.currentTimeMillis() + ".jpg");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, stream);
        } catch (IOException e) {
            setResult(RESULT_CANCELED);
            finish();
            return;
        } finally {
            scaled.recycle();
        }
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_OUTPUT, output.getAbsolutePath()));
        finish();
    }

    @Override protected void onDestroy() {
        if (source != null) source.recycle();
        source = null;
        super.onDestroy();
    }
}
