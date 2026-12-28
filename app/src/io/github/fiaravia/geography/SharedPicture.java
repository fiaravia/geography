package io.github.fiaravia.geography;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.Picture;
import android.graphics.drawable.PictureDrawable;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public final class SharedPicture extends ContentProvider {

    private static final String TYPE = "image/png";
    private static final int WIDTH = 1080;

    static void send(Activity activity, PictureDrawable drawing, String name, String text) {
        Picture picture = drawing.getPicture();
        Bitmap bitmap = Bitmap.createBitmap(picture, WIDTH, WIDTH * picture.getHeight() / picture.getWidth(),
                Bitmap.Config.ARGB_8888);
        File file = new File(activity.getCacheDir(), name + ".png");
        try (OutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (IOException e) {
            return;
        }
        Uri uri = new Uri.Builder().scheme("content").authority(activity.getPackageName() + ".picture")
                .appendPath(file.getName()).build();
        Intent intent = new Intent(Intent.ACTION_SEND)
                .setType(TYPE)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, text)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri(null, uri));
        activity.startActivity(Intent.createChooser(intent, null));
    }

    private File file(Uri uri) {
        return new File(getContext().getCacheDir(), new File(uri.getPath()).getName());
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String selection, String[] arguments, String order) {
        MatrixCursor result = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        result.addRow(new Object[]{file(uri).getName(), file(uri).length()});
        return result;
    }

    @Override
    public String getType(Uri uri) {
        return TYPE;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] arguments) {
        return 0;
    }

    @Override
    public int delete(Uri uri, String selection, String[] arguments) {
        return 0;
    }
}
