package com.timespace.mailbox;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import okhttp3.MultipartBody;
import retrofit2.Call;
import retrofit2.http.*;

interface ComposeApi {
    @Multipart
    @POST("api/files/upload")
    Call<ApiResponse<JsonObject>> upload(@Part MultipartBody.Part file);

    @POST("api/capsules")
    Call<ApiResponse<JsonElement>> seal(@Body JsonObject request);
}