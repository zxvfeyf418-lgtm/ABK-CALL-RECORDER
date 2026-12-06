package com.abk.callrecorder;
import android.os.ParcelFileDescriptor;
interface IABKPrivilegedRecorder {
    int getHostUid() = 1;
    boolean isReady() = 2;
    int startCapture(in ParcelFileDescriptor output, int sampleRate) = 3;
    void stopCapture() = 4;
    String getLastError() = 5;
    void destroy() = 16777114;
}