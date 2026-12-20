package com.timespace.mailbox;

import android.content.Context;
import com.bumptech.glide.Glide;
import com.bumptech.glide.Registry;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.module.AppGlideModule;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader;
import com.bumptech.glide.signature.ObjectKey;
import java.io.InputStream;
import okhttp3.OkHttpClient;

@GlideModule
public final class AuthGlideModule extends AppGlideModule {
    @Override public void registerComponents(Context context, Glide glide, Registry registry) {
        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(new AuthInterceptor(context, true)).build();
        registry.replace(GlideUrl.class, InputStream.class, new OkHttpUrlLoader.Factory(client));
    }
    public static com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> file(Context context, long id) {
        SessionManager session = SessionManager.get(context);
        synchronized (session) {
            return Glide.with(context).load(session.serverUrl() + "api/files/" + id)
                    .signature(new ObjectKey(session.serverUrl() + "#" + session.userId()));
        }
    }
}
