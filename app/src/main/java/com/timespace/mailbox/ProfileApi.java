package com.timespace.mailbox;

import com.google.gson.JsonObject;
import okhttp3.MultipartBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;

/** 个人中心：资料、偏好、头像与密码。 */
interface ProfileApi {
    class Profile {
        long userId;
        String username;
        String nickname;
        String signature;
        String birthday;
        Long avatarFileId;
        Integer defaultCapsuleSkin;
        Integer defaultLetterSkin;
        Boolean animationEnabled;
        Boolean remindEnabled;
        String createdAt;
        Integer daysSinceJoin;
    }

    class Patch {
        String nickname;
        String signature;
        String birthday;
        Integer defaultCapsuleSkin;
        Integer defaultLetterSkin;
        Boolean animationEnabled;
        Boolean remindEnabled;

        static Patch nickname(String value) {
            Patch patch = new Patch();
            patch.nickname = value;
            return patch;
        }

        static Patch signature(String value) {
            Patch patch = new Patch();
            patch.signature = value;
            return patch;
        }

        static Patch birthday(String value) {
            Patch patch = new Patch();
            patch.birthday = value;
            return patch;
        }

        static Patch capsuleSkin(int value) {
            Patch patch = new Patch();
            patch.defaultCapsuleSkin = value;
            return patch;
        }

        static Patch letterSkin(int value) {
            Patch patch = new Patch();
            patch.defaultLetterSkin = value;
            return patch;
        }

        static Patch animation(boolean value) {
            Patch patch = new Patch();
            patch.animationEnabled = value;
            return patch;
        }

        static Patch remind(boolean value) {
            Patch patch = new Patch();
            patch.remindEnabled = value;
            return patch;
        }
    }

    class PasswordChange {
        String oldPassword;
        String newPassword;

        PasswordChange(String oldPassword, String newPassword) {
            this.oldPassword = oldPassword;
            this.newPassword = newPassword;
        }
    }

    @GET("api/user/profile")
    Call<ApiResponse<Profile>> profile();

    @PUT("api/user/profile")
    Call<ApiResponse<Profile>> update(@Body Patch patch);

    @Multipart
    @POST("api/user/avatar")
    Call<ApiResponse<JsonObject>> avatar(@Part MultipartBody.Part file);

    @PUT("api/user/password")
    Call<ApiResponse<JsonObject>> password(@Body PasswordChange body);
}
