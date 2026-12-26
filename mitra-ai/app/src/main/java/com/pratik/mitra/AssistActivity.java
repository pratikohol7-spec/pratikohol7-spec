package com.pratik.mitra;

import android.content.Intent;

/** The small pop-up that opens over other apps when Mitra AI is the default assistant. */
public class AssistActivity extends MainActivity {
    @Override
    protected boolean isAssist() {
        return true;
    }

    /** Opened again while it was still in the background: begin a new question. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        js("window.onAssist && onAssist", "");
    }
}
