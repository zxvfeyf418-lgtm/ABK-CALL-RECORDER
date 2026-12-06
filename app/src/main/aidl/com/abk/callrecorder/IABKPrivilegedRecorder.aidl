package com.abk.callrecorder;
import android.os.ParcelFileDescriptor;
interface IABKPrivilegedRecorder {
    int getHostUid();
    boolean isReady();
    int startCapture(in ParcelFileDescriptor output, int sampleRate);
    void stopCapture();
    String getLastError();
    void destroy() = 16777114;
}