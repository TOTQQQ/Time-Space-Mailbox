package com.timespace.mailbox;

import android.content.Context;
import com.amap.api.location.AMapLocation;
import com.amap.api.location.AMapLocationClient;
import com.amap.api.location.AMapLocationClientOption;
import com.amap.api.location.AMapLocationListener;
import com.amap.api.maps.MapsInitializer;

public class LocationHelper {
    public interface Callback {
        void onSuccess(LocationPayload payload);
        void onFail(String message);
    }

    private final Context app;
    private AMapLocationClient client;

    public LocationHelper(Context context) {
        this.app = context.getApplicationContext();
        // 高德 SDK 6.x 隐私合规
        MapsInitializer.updatePrivacyShow(app, true, true);
        MapsInitializer.updatePrivacyAgree(app, true);
        AMapLocationClient.updatePrivacyShow(app, true, true);
        AMapLocationClient.updatePrivacyAgree(app, true);
    }

    public void requestOnce(Callback callback) {
        try {
            if (client == null) {
                client = new AMapLocationClient(app);
            }
            AMapLocationClientOption option = new AMapLocationClientOption();
            option.setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy);
            option.setOnceLocation(true);
            option.setOnceLocationLatest(true);
            option.setNeedAddress(false);
            option.setLocationCacheEnable(false);
            client.setLocationOption(option);

            AMapLocationListener listener = location -> {
                if (location == null) {
                    callback.onFail("定位失败，请稍后重试");
                    return;
                }
                if (location.getErrorCode() != 0) {
                    callback.onFail("定位失败(" + location.getErrorCode() + "): " + location.getErrorInfo());
                    return;
                }
                if (location.getAccuracy() > 50.0) {
                    callback.onFail("当前 GPS 信号较弱，请移步空旷处重试");
                    return;
                }
                LocationPayload p = new LocationPayload(
                        location.getLatitude(), location.getLongitude(),
                        (double) location.getAccuracy(), location.getTime());
                callback.onSuccess(p);
            };
            client.setLocationListener(listener);
            client.startLocation();
        } catch (Exception e) {
            callback.onFail("定位初始化失败：" + e.getMessage());
        }
    }

    public void destroy() {
        if (client != null) {
            client.stopLocation();
            client.onDestroy();
            client = null;
        }
    }
}