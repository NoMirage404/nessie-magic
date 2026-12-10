package org.inputweave.extension;

/** A result is accepted only for the current requestId. No input/output persistence. */
oneway interface ILocalCallback {
    void onResult(String requestId, String text);
    void onError(String requestId, int code, String safeMessage);
}
