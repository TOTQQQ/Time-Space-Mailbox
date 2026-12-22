package com.timespace.mailbox;

import com.google.gson.JsonObject;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;

/** 成员 E：账号认证、生日设置与演示沙盒接口。 */
interface AuthApi {
    class Credentials {
        String username;
        String password;
        Credentials(String username, String password) {
            this.username = username;
            this.password = password;
        }
    }

    class Account {
        long userId;
        String username;
        String token;
        Boolean isDemoAccount;
        String birthday;
    }

    class Birthday {
        String birthday;
        Birthday(String birthday) { this.birthday = birthday; }
    }

    class DemoState {
        long timeOffsetSeconds;
        String currentDemoTime;
        Double mockLat;
        Double mockLng;
    }

    @POST("api/auth/login")
    Call<ApiResponse<Account>> login(@Body Credentials body);

    @POST("api/auth/register")
    Call<ApiResponse<Account>> register(@Body Credentials body);

    @PUT("api/user/birthday")
    Call<ApiResponse<JsonObject>> birthday(@Body Birthday body);

    @GET("api/demo/state")
    Call<ApiResponse<DemoState>> demoState();

    @POST("api/demo/advance-time")
    Call<ApiResponse<JsonObject>> advanceTime(@Body JsonObject body);

    @POST("api/demo/set-location")
    Call<ApiResponse<JsonObject>> setLocation(@Body JsonObject body);

    @POST("api/demo/trigger-blindbox")
    Call<ApiResponse<JsonObject>> triggerBlindbox(@Body JsonObject body);

    @POST("api/demo/reset")
    Call<ApiResponse<JsonObject>> resetDemo();
}
