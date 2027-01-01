package com.timespace.mailbox;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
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
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable timeout;
    private int requestId;

    public LocationHelper(Context context) {
        this.app = context.getApplicationContext();
        // 高德 SDK 6.x 隐私合规
        MapsInitializer.updatePrivacyShow(app, true, true);
        MapsInitializer.updatePrivacyAgree(app, true);
        AMapLocationClient.updatePrivacyShow(app, true, true);
        AMapLocationClient.updatePrivacyAgree(app, true);
    }

    public void requestOnce(Callback callback) {
        request(callback, false);
    }

    public void requestForSeal(Callback callback) {
        request(callback, true);
    }

    private void request(Callback callback, boolean waitForAccuracy) {
        destroy();
        int id = requestId;
        float[] bestAccuracy = {Float.POSITIVE_INFINITY};
        try {
            if (client == null) {
                client = new AMapLocationClient(app);
            }
            AMapLocationClientOption option = new AMapLocationClientOption();
            option.setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy);
            option.setOnceLocation(!waitForAccuracy);
            option.setOnceLocationLatest(!waitForAccuracy);
            if (waitForAccuracy) option.setInterval(2000L);
            option.setOffset(true);
            option.setMockEnable(false);
            option.setNeedAddress(false);
            option.setLocationCacheEnable(false);
            client.setLocationOption(option);

            AMapLocationListener listener = location -> {
                if (id != requestId) return;
                if (location == null) {
                    destroy();
                    callback.onFail("定位失败，请稍后重试");
                    return;
                }
                if (location.getErrorCode() != 0) {
                    destroy();
                    callback.onFail("定位失败(" + location.getErrorCode() + "): " + location.getErrorInfo());
                    return;
                }
                if (location.isMock() || !AMapLocation.COORD_TYPE_GCJ02.equalsIgnoreCase(location.getCoordType())) {
                    destroy();
                    callback.onFail("未获得真实的高德坐标，请重新定位或手动选点");
                    return;
                }
                if (!(location.getAccuracy() > 0 && location.getAccuracy() <= 50.0)) {
                    if (waitForAccuracy) {
                        if (location.getAccuracy() > 0) bestAccuracy[0] = Math.min(bestAccuracy[0], location.getAccuracy());
                        return;
                    }
                    destroy();
                    callback.onFail("当前 GPS 信号较弱，请移步空旷处重试");
                    return;
                }
                LocationPayload p = new LocationPayload(
                        location.getLatitude(), location.getLongitude(),
                        (double) location.getAccuracy(), location.getTime());
                destroy();
                callback.onSuccess(p);
            };
            client.setLocationListener(listener);
            if (waitForAccuracy) {
                timeout = () -> {
                    if (id != requestId) return;
                    String detail = Float.isInfinite(bestAccuracy[0]) ? "尚未取得有效精度" :
                            "本次最佳定位误差约 " + Math.round(bestAccuracy[0]) + " 米";
                    destroy();
                    callback.onFail(detail + "，封存需要 50 米以内。请到空旷处重试");
                };
                handler.postDelayed(timeout, 30000L);
            }
            client.startLocation();
        } catch (Exception e) {
            destroy();
            callback.onFail("定位初始化失败：" + e.getMessage());
        }
    }

    public void destroy() {
        requestId++;
        if (timeout != null) {
            handler.removeCallbacks(timeout);
            timeout = null;
        }
        if (client != null) {
            client.stopLocation();
            client.onDestroy();
            client = null;
        }
    }
}