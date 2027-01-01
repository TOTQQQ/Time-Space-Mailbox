package com.timespace.mailbox;

import com.google.gson.JsonObject;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.*;

interface CapsuleApi {
    enum Filter { ALL, SEALED, READY, UNLOCKED }

    class Summary {
        long id;
        String title;
        String moodTag;
        int themeStyle;
        String createdAt;
        int replyCount;
        int status;
        boolean canOpen;
        int unlockType;
        String unlockTime;
        String locationName;
        Integer unlockRadius;
        Double currentDistance;
        boolean ready() { return status == 0 && canOpen; }
    }

    class Page {
        long total;
        Long sealedCount;
        Long readyCount;
        Long unlockedCount;
        List<Summary> records;
    }

    @GET("api/capsules")
    Call<ApiResponse<Page>> list(@Query("filter") Filter filter,
                                 @Query("currentLat") Double lat, @Query("currentLng") Double lng,
                                 @Query("accuracy") Double accuracy, @Query("locationTime") Long locationTime,
                                 @Query("coordinateType") String coordinateType, @Query("page") int page,
                                 @Query("size") int size);

    @POST("api/capsules/{id}/unlock")
    Call<ApiResponse<JsonObject>> unlock(@Path("id") long id, @Body JsonObject location);

    @DELETE("api/capsules/{id}")
    Call<ApiResponse<JsonObject>> destroy(@Path("id") long id);

    @POST("api/capsules/{id}/location-ping")
    Call<ApiResponse<JsonObject>> locationPing(@Path("id") long id, @Body JsonObject location);

    @GET("api/capsules/check-ready")
    Call<ApiResponse<List<JsonObject>>> checkReady(
            @Query("currentLat") Double lat, @Query("currentLng") Double lng,
            @Query("accuracy") Double accuracy, @Query("locationTime") Long locationTime,
            @Query("coordinateType") String coordinateType);

    @POST("api/capsules/{id}/notification-ack")
    Call<ApiResponse<JsonObject>> notificationAck(@Path("id") long id);
}