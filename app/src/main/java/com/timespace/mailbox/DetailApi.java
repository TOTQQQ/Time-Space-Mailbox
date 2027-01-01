package com.timespace.mailbox;

import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Member B: detail, reply and timeline endpoints frozen in PRD v2.1.1 chapter 10. */
interface DetailApi {

    final class Reply {
        @SerializedName(value = "id", alternate = "replyId")
        long id;
        @SerializedName(value = "replyContent", alternate = {"content", "reply_content"})
        String replyContent;
        @SerializedName(value = "createdAt", alternate = "created_at")
        String createdAt;
        @SerializedName(value = "compareImageFileId", alternate = "compare_image_file_id")
        Long compareImageFileId;
    }

    final class Detail {
        long id;
        String title;
        @SerializedName(value = "moodTag", alternate = "mood_tag")
        String moodTag;
        @SerializedName(value = "themeStyle", alternate = "theme_style")
        int themeStyle;
        @SerializedName(value = "unlockType", alternate = "unlock_type")
        int unlockType;
        int status;
        @SerializedName(value = "replyCount", alternate = "reply_count")
        int replyCount;
        @SerializedName(value = "canOpen", alternate = "can_open")
        boolean canOpen;
        @SerializedName(value = "unlockTime", alternate = "unlock_time")
        String unlockTime;
        @SerializedName(value = "locationName", alternate = "location_name")
        String locationName;
        String locationAddress;
        Double targetLat, targetLng;
        @SerializedName(value = "createdAt", alternate = "created_at")
        String createdAt;
        @SerializedName(value = "unlockedAt", alternate = "unlocked_at")
        String unlockedAt;
        String content;
        @SerializedName(value = "imageFileId", alternate = "image_file_id")
        Long imageFileId;
        List<Reply> replies;
    }

    final class Event {
        @SerializedName(value = "capsuleId", alternate = "capsule_id")
        long capsuleId;
        @SerializedName(value = "eventType", alternate = {"type", "event_type"})
        String eventType;
        String title;
        @SerializedName(value = "eventTime", alternate = {"createdAt", "created_at", "time"})
        String eventTime;
        @SerializedName(value = "snippet", alternate = {"content", "summary"})
        String snippet;
        @SerializedName(value = "imageFileId", alternate = "image_file_id")
        Long imageFileId;
    }

    final class Group {
        int year;
        List<Event> events;
    }

    @GET("api/capsules/{id}")
    Call<ApiResponse<Detail>> detail(@Path("id") long id);

    @GET("api/capsules/timeline")
    Call<ApiResponse<List<Group>>> timeline(@Query("page") int page, @Query("size") int size);

    @POST("api/capsules/{id}/replies")
    Call<ApiResponse<Reply>> reply(@Path("id") long id, @Body JsonObject body);

    @DELETE("api/capsules/{id}")
    Call<ApiResponse<JsonObject>> destroy(@Path("id") long id);
}
