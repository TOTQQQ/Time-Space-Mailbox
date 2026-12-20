package com.timespace.mailbox;

import android.content.Context;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class RetrofitClient {
    static final String ROUTER = "https://mailbox.invalid/";
    private static Retrofit retrofit;
    private RetrofitClient() {}
    public static synchronized Retrofit get(Context context) {
        if (retrofit == null) {
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(new AuthInterceptor(context, false)).build();
            retrofit = new Retrofit.Builder().baseUrl(ROUTER).client(client)
                    .addConverterFactory(GsonConverterFactory.create()).build();
        }
        return retrofit;
    }
}
