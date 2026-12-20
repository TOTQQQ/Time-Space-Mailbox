package com.timespace.mailbox;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import java.io.*;

final class ComposePhoto {
    static void compress(ContentResolver resolver, Uri source, File output) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(source)) {
            BitmapFactory.decodeStream(input, null, options);
        }
        int edge = Math.max(options.outWidth, options.outHeight);
        if (edge <= 0) throw new IOException("无法读取图片");
        options.inSampleSize = 1;
        while (edge / options.inSampleSize > 2160) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap bitmap;
        try (InputStream input = resolver.openInputStream(source)) {
            bitmap = BitmapFactory.decodeStream(input, null, options);
        }
        if (bitmap == null) throw new IOException("无法解码图片");
        try {
            int degrees = rotation(resolver, source);
            if (degrees != 0) {
                Matrix matrix = new Matrix();
                matrix.postRotate(degrees);
                Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
                if (rotated != bitmap) {
                    bitmap.recycle();
                    bitmap = rotated;
                }
            }
            int limit = 1080;
            while (true) {
                int longest = Math.max(bitmap.getWidth(), bitmap.getHeight());
                if (longest > limit) {
                    Bitmap scaled = Bitmap.createScaledBitmap(bitmap,
                            Math.max(1, bitmap.getWidth() * limit / longest),
                            Math.max(1, bitmap.getHeight() * limit / longest), true);
                    bitmap.recycle();
                    bitmap = scaled;
                }
                try (FileOutputStream stream = new FileOutputStream(output)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 70, stream)) throw new IOException("压缩失败");
                }
                if (output.length() <= 300_000) return;
                if (limit <= 64) throw new IOException("图片超过大小限制");
                limit /= 2;
            }
        } finally {
            bitmap.recycle();
        }
    }

    private static int rotation(ContentResolver resolver, Uri source) {
        try (InputStream input = resolver.openInputStream(source)) {
            if (input == null) return 0;
            ExifInterface exif = new ExifInterface(input);
            switch (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                case ExifInterface.ORIENTATION_ROTATE_90: return 90;
                case ExifInterface.ORIENTATION_ROTATE_180: return 180;
                case ExifInterface.ORIENTATION_ROTATE_270: return 270;
                default: return 0;
            }
        } catch (IOException ignored) {
            return 0;
        }
    }
}
