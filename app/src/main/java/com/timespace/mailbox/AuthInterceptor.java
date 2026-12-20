package com.timespace.mailbox;

import android.content.Context;
import android.content.Intent;
import com.google.gson.JsonObject;
import com.google.gson.Gson;
import java.io.IOException;
import okhttp3.*;

public final class AuthInterceptor implements Interceptor {
    private final SessionManager session;
    private final boolean filesOnly;
    AuthInterceptor(Context context, boolean filesOnly) {
        session = SessionManager.get(context);
        this.filesOnly = filesOnly;
    }
    @Override public Response intercept(Chain chain) throws IOException {
        Request original = chain.request();
        HttpUrl url = original.url();
        Request.Builder builder = original.newBuilder();
        String token;
        String origin;
        synchronized (session) {
            origin = session.serverUrl();
            HttpUrl base = HttpUrl.get(origin);
            if (!filesOnly && url.toString().startsWith(RetrofitClient.ROUTER)) {
                url = url.newBuilder().scheme(base.scheme()).host(base.host()).port(base.port()).build();
                builder.url(url);
            }
            boolean trusted = url.toString().startsWith(origin) && url.encodedPath().startsWith("/api/");
            boolean file = original.method().equals("GET") && url.encodedPath().matches("/api/files/[^/]+");
            token = trusted && (!filesOnly || file) ? session.token() : "";
            if (!token.isEmpty()) builder.header("Authorization", "Bearer " + token);
        }
        Response response = chain.proceed(builder.build());
        if (!token.isEmpty() && response.body() != null && response.body().contentType() != null
                && response.body().contentType().subtype().contains("json")) {
            try {
                JsonObject json = new Gson().fromJson(response.peekBody(65536).string(), JsonObject.class);
                if (json != null && json.has("code") && json.get("code").getAsInt() == 4010) {
                    synchronized (session) {
                        if (origin.equals(session.serverUrl()) && token.equals(session.token())) {
                            session.logout();
                            session.app.startActivity(new Intent(session.app, LoginActivity.class)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                        }
                    }
                }
            } catch (com.google.gson.JsonParseException | NumberFormatException ignored) {
                // Retrofit retains the original response for decoding.
            }
        }
        return response;
    }
}
