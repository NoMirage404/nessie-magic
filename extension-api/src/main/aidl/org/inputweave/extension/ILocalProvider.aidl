package org.inputweave.extension;
import android.os.Bundle;
import org.inputweave.extension.ILocalCallback;

/** Explicit, certificate-pinned IPC. Extensions must validate Binder.getCallingUid(). */
interface ILocalProvider {
    int apiVersion();
    String modelsJson();
    oneway void generate(String requestId, String modelId, String systemPrompt, String text,
        in Bundle limits, ILocalCallback callback);
    oneway void cancel(String requestId);
    oneway void unload();
}
