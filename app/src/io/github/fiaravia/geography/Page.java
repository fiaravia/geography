package io.github.fiaravia.geography;

import android.app.Activity;
import android.content.Context;

abstract class Page extends Activity {

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Language.apply(base));
    }

    @Override
    public void onContentChanged() {
        super.onContentChanged();
        WholeWords.keep(getWindow().getDecorView());
    }
}
