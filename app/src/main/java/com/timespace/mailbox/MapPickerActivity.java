package com.timespace.mailbox;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.amap.api.location.AMapLocationClient;
import com.amap.api.maps.AMap;
import com.amap.api.maps.CameraUpdateFactory;
import com.amap.api.maps.MapView;
import com.amap.api.maps.MapsInitializer;
import com.amap.api.maps.model.BitmapDescriptorFactory;
import com.amap.api.maps.model.CameraPosition;
import com.amap.api.maps.model.Circle;
import com.amap.api.maps.model.CircleOptions;
import com.amap.api.maps.model.LatLng;
import com.amap.api.maps.model.Marker;
import com.amap.api.maps.model.MarkerOptions;
import com.amap.api.services.core.AMapException;
import com.amap.api.services.core.LatLonPoint;
import com.amap.api.services.core.ServiceSettings;
import com.amap.api.services.geocoder.GeocodeResult;
import com.amap.api.services.geocoder.GeocodeSearch;
import com.amap.api.services.geocoder.RegeocodeAddress;
import com.amap.api.services.geocoder.RegeocodeQuery;
import com.amap.api.services.geocoder.RegeocodeResult;

public class MapPickerActivity extends AppCompatActivity {
    // 与 ComposeActivity 的 map launcher 对齐
    public static final String EXTRA_LAT = "targetLat";
    public static final String EXTRA_LNG = "targetLng";
    public static final String EXTRA_NAME = "locationName";
    public static final String EXTRA_RADIUS = "radius";

    private MapView mapView;
    private AMap aMap;
    private Marker centerMarker;
    private Circle radiusCircle;
    private GeocodeSearch geocodeSearch;
    private TextView addressText;

    private int radius = 300;
    private LatLng selectedLatLng;
    private String selectedName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 高德地图、定位、搜索 SDK 隐私合规
        MapsInitializer.updatePrivacyShow(this, true, true);
        MapsInitializer.updatePrivacyAgree(this, true);
        AMapLocationClient.updatePrivacyShow(this, true, true);
        AMapLocationClient.updatePrivacyAgree(this, true);
        ServiceSettings.updatePrivacyShow(this, true, true);
        ServiceSettings.updatePrivacyAgree(this, true);

        setContentView(R.layout.activity_map_picker);

        mapView = findViewById(R.id.map_view);
        mapView.onCreate(savedInstanceState);
        aMap = mapView.getMap();
        addressText = findViewById(R.id.address_text);
        RadioGroup radiusGroup = findViewById(R.id.radius_group);
        Button confirm = findViewById(R.id.confirm_btn);

        try {
            geocodeSearch = new GeocodeSearch(this);
            geocodeSearch.setOnGeocodeSearchListener(new GeocodeSearch.OnGeocodeSearchListener() {
                @Override
                public void onRegeocodeSearched(RegeocodeResult result, int code) {
                    if (code == AMapException.CODE_AMAP_SUCCESS && result != null
                            && result.getRegeocodeAddress() != null) {
                        RegeocodeAddress address = result.getRegeocodeAddress();
                        String name = address.getFormatAddress();
                        if (name == null || name.isEmpty()) name = address.getTownship();
                        if (name == null || name.isEmpty()) name = "已选择位置";
                        selectedName = name;
                        addressText.setText(selectedName);
                    } else {
                        android.util.Log.w("MapPicker", "regeocode failed code=" + code);
                        if (selectedName == null || selectedName.isEmpty()) {
                            selectedName = "已选择位置";
                            addressText.setText(selectedName);
                        }
                    }
                }

                @Override
                public void onGeocodeSearched(GeocodeResult geocodeResult, int i) {
                    // not used
                }
            });
        } catch (AMapException e) {
            e.printStackTrace();
            addressText.setText("地址解析服务不可用，仍可拖动选点");
        }

        double lat = getIntent().getDoubleExtra(EXTRA_LAT, 39.90923);
        double lng = getIntent().getDoubleExtra(EXTRA_LNG, 116.397428);
        radius = getIntent().getIntExtra(EXTRA_RADIUS, 300);
        selectedLatLng = new LatLng(lat, lng);

        aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(selectedLatLng, 15));
        centerMarker = aMap.addMarker(new MarkerOptions()
                .position(selectedLatLng)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
        radiusCircle = aMap.addCircle(new CircleOptions()
                .center(selectedLatLng)
                .radius(radius)
                .strokeColor(Color.parseColor("#7C6CF0"))
                .fillColor(Color.parseColor("#337C6CF0"))
                .strokeWidth(2));

        if (radius == 100) radiusGroup.check(R.id.radius_100);
        else if (radius == 500) radiusGroup.check(R.id.radius_500);
        else radiusGroup.check(R.id.radius_300);

        reverseGeocode(selectedLatLng);

        aMap.setOnCameraChangeListener(new AMap.OnCameraChangeListener() {
            @Override
            public void onCameraChange(CameraPosition cameraPosition) {
            }

            @Override
            public void onCameraChangeFinish(CameraPosition cameraPosition) {
                selectedLatLng = cameraPosition.target;
                if (centerMarker != null) centerMarker.setPosition(selectedLatLng);
                if (radiusCircle != null) radiusCircle.setCenter(selectedLatLng);
                reverseGeocode(selectedLatLng);
            }
        });

        radiusGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.radius_100) radius = 100;
            else if (checkedId == R.id.radius_500) radius = 500;
            else radius = 300;
            if (radiusCircle != null) radiusCircle.setRadius(radius);
        });

        confirm.setOnClickListener(v -> {
            if (selectedLatLng == null) {
                Toast.makeText(this, "请在地图上选定一个目标地点", Toast.LENGTH_SHORT).show();
                return;
            }
            if (selectedName == null || selectedName.isEmpty()) {
                selectedName = "已选择位置";
            }
            Intent data = new Intent();
            data.putExtra(EXTRA_LAT, selectedLatLng.latitude);
            data.putExtra(EXTRA_LNG, selectedLatLng.longitude);
            data.putExtra(EXTRA_NAME, selectedName);
            data.putExtra(EXTRA_RADIUS, radius);
            setResult(RESULT_OK, data);
            finish();
        });
    }

    private void reverseGeocode(@NonNull LatLng latLng) {
        if (geocodeSearch == null) return;
        RegeocodeQuery query = new RegeocodeQuery(
                new LatLonPoint(latLng.latitude, latLng.longitude),
                200f,
                GeocodeSearch.AMAP);
        geocodeSearch.getFromLocationAsyn(query);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mapView != null) mapView.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mapView != null) mapView.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mapView != null) mapView.onSaveInstanceState(outState);
    }
}