package com.timespace.mailbox;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.amap.api.location.AMapLocationClient;
import com.amap.api.maps.*;
import com.amap.api.maps.model.*;
import com.amap.api.services.core.*;
import com.amap.api.services.geocoder.*;
import com.amap.api.services.poisearch.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MapPickerActivity extends AppCompatActivity {
    public static final String EXTRA_LAT = "targetLat", EXTRA_LNG = "targetLng",
            EXTRA_NAME = "locationName", EXTRA_ADDRESS = "locationAddress", EXTRA_RADIUS = "radius";
    private TextureMapView mapView;
    private AMap map;
    private Marker marker;
    private Circle circle;
    private TextView status;
    private EditText keyword;
    private LocationHelper locator;
    private LatLng selected, namedPoint;
    private String name, address, poiName;
    private int radius, revision, locationRequest, searchRequest;
    private boolean touched;
    private List<PoiItem> nearby = new ArrayList<>();
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final ActivityResultLauncher<String[]> permissions = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), grants -> {
                if (hasPermission()) locate();
                else message("未获得定位权限。可搜索或拖动地图选点，也可在系统设置中授权后重新定位。");
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        MapsInitializer.updatePrivacyShow(this, true, true);
        MapsInitializer.updatePrivacyAgree(this, true);
        AMapLocationClient.updatePrivacyShow(this, true, true);
        AMapLocationClient.updatePrivacyAgree(this, true);
        ServiceSettings.updatePrivacyShow(this, true, true);
        ServiceSettings.updatePrivacyAgree(this, true);
        setContentView(R.layout.activity_map_picker);
        mapView = findViewById(R.id.map_view);
        mapView.onCreate(state);
        map = mapView.getMap();
        map.getUiSettings().setScaleControlsEnabled(true);
        status = findViewById(R.id.address_text);
        keyword = findViewById(R.id.keyword);
        findViewById(R.id.back_btn).setOnClickListener(v -> finish());
        findViewById(R.id.locate).setOnClickListener(v -> requestLocation());
        findViewById(R.id.search).setOnClickListener(v -> search());
        keyword.setOnEditorActionListener((v,id,event) -> { search(); return true; });
        findViewById(R.id.nearby).setOnClickListener(v -> showNearby());
        status.setOnClickListener(v -> { if (selected != null) resolve(selected); });
        findViewById(R.id.confirm_btn).setEnabled(false);
        findViewById(R.id.confirm_btn).setOnClickListener(v -> {
            if (selected == null || address == null) return;
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_LAT, selected.latitude)
                    .putExtra(EXTRA_LNG, selected.longitude).putExtra(EXTRA_NAME, name)
                    .putExtra(EXTRA_ADDRESS, address).putExtra(EXTRA_RADIUS, radius));
            finish();
        });
        radius = getIntent().getIntExtra(EXTRA_RADIUS, 300);
        android.widget.RadioGroup group = findViewById(R.id.radius_group);
        group.check(radius == 100 ? R.id.radius_100 : radius == 500 ? R.id.radius_500 : R.id.radius_300);
        group.setOnCheckedChangeListener((g,id) -> {
            radius = id == R.id.radius_100 ? 100 : id == R.id.radius_500 ? 500 : 300;
            if (circle != null) circle.setRadius(radius);
        });
        map.setOnMapTouchListener(e -> {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                touched = true;
                locationRequest++;
            }
        });
        map.setOnMapClickListener(p -> focus(p, null));
        map.setOnCameraChangeListener(new AMap.OnCameraChangeListener() {
            public void onCameraChange(CameraPosition c) {
                if (touched || selected != null) {
                    revision++;
                    address = null;
                    findViewById(R.id.confirm_btn).setEnabled(false);
                    draw(c.target);
                }
            }
            public void onCameraChangeFinish(CameraPosition c) {
                if (touched || selected != null) resolve(c.target);
            }
        });
        double lat = getIntent().getDoubleExtra(EXTRA_LAT, Double.NaN);
        double lng = getIntent().getDoubleExtra(EXTRA_LNG, Double.NaN);
        if (Math.abs(lat) <= 90 && Math.abs(lng) <= 180) focus(new LatLng(lat,lng), getIntent().getStringExtra(EXTRA_NAME));
        else requestLocation();
    }

    private void draw(LatLng point) {
        if (marker == null) {
            marker = map.addMarker(new MarkerOptions().position(point));
            circle = map.addCircle(new CircleOptions().center(point).radius(radius)
                    .strokeColor(Color.rgb(9,118,109)).fillColor(0x2609766D).strokeWidth(2));
        } else {
            marker.setPosition(point);
            circle.setCenter(point);
        }
    }

    private void focus(LatLng point, String title) {
        locationRequest++;
        namedPoint = point;
        poiName = title;
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(point, 16));
        resolve(point);
    }

    private void resolve(LatLng point) {
        int id = ++revision;
        selected = point;
        draw(point);
        address = null;
        nearby.clear();
        findViewById(R.id.confirm_btn).setEnabled(false);
        status.setText("正在查询所选位置的地址…");
        io.execute(() -> {
            try {
                RegeocodeQuery query = new RegeocodeQuery(new LatLonPoint(point.latitude, point.longitude), 500, GeocodeSearch.AMAP);
                query.setExtensions("all");
                RegeocodeAddress result = new GeocodeSearch(this).getFromLocation(query);
                runOnUiThread(() -> {
                    if (id != revision || isFinishing() || isDestroyed()) return;
                    if (result == null || result.getFormatAddress() == null || result.getFormatAddress().trim().isEmpty()) {
                        status.setText("未查到详细地址，点击重试或换一个位置");
                        return;
                    }
                    address = result.getFormatAddress();
                    boolean same = namedPoint != null && Math.abs(namedPoint.latitude-point.latitude)<0.00001
                            && Math.abs(namedPoint.longitude-point.longitude)<0.00001;
                    name = same && poiName != null ? poiName : result.getTownship();
                    if (name == null || name.trim().isEmpty()) name = address;
                    if (result.getPois() != null) nearby.addAll(result.getPois());
                    status.setText(name.equals(address) ? address : name + "\n" + address);
                    findViewById(R.id.confirm_btn).setEnabled(true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> { if (id == revision) status.setText("地址查询失败，检查网络后点击重试 · " + e.getMessage()); });
            }
        });
    }

    private boolean hasPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocation() {
        if (hasPermission()) locate();
        else permissions.launch(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION});
    }

    private void locate() {
        int id = ++locationRequest;
        if (locator != null) locator.destroy();
        locator = new LocationHelper(this);
        message("正在获取当前位置…");
        locator.requestOnce(new LocationHelper.Callback() {
            public void onSuccess(LocationPayload p) {
                if (id == locationRequest) focus(new LatLng(p.currentLat, p.currentLng), null);
            }
            public void onFail(String reason) {
                if (id == locationRequest) message(reason + "。可重新定位或搜索选点");
            }
        });
    }

    private void message(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }

    private void showNearby() {
        if (nearby.isEmpty()) {
            message("此处暂无附近地点，可拖动地图或搜索关键词");
            return;
        }
        List<PoiItem> items = new ArrayList<>(nearby);
        String[] labels = new String[items.size()];
        for (int i=0;i<labels.length;i++) labels[i] = items.get(i).getTitle();
        new AlertDialog.Builder(this).setTitle("选点附近").setItems(labels,(dialog,i) -> {
            PoiItem p = items.get(i);
            choose(p.getLatLonPoint(),p.getTitle());
        }).show();
    }

    private void choose(LatLonPoint p,String title) {
        if (p != null) focus(new LatLng(p.getLatitude(),p.getLongitude()), title);
    }

    private void search() {
        String term = keyword.getText().toString().trim();
        if (term.isEmpty()) { keyword.setError("请输入地点名称"); return; }
        int id = ++searchRequest;
        message("正在搜索地点…");
        io.execute(() -> {
            try {
                PoiSearchV2.Query q = new PoiSearchV2.Query(term,"","");
                q.setPageSize(15);
                PoiResultV2 result = new PoiSearchV2(this,q).searchPOI();
                runOnUiThread(() -> {
                    if (id != searchRequest || isFinishing() || isDestroyed()) return;
                    if (result == null || result.getPois().isEmpty()) { message("没有找到匹配地点，请尝试加入城市名"); return; }
                    List<PoiItemV2> items = result.getPois();
                    String[] labels = new String[items.size()];
                    for (int i=0;i<labels.length;i++) {
                        PoiItemV2 p = items.get(i);
                        labels[i] = p.getTitle() + "\n" + p.getCityName() + p.getAdName() + p.getSnippet();
                    }
                    new AlertDialog.Builder(this).setTitle("选择搜索结果").setItems(labels,(dialog,i) -> {
                        PoiItemV2 p = items.get(i);
                        choose(p.getLatLonPoint(), p.getTitle());
                    }).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> { if (id == searchRequest) message("搜索失败，请检查网络后重试 · " + e.getMessage()); });
            }
        });
    }

    @Override protected void onResume() { super.onResume(); mapView.onResume(); }
    @Override protected void onPause() { mapView.onPause(); super.onPause(); }
    @Override protected void onSaveInstanceState(@NonNull Bundle out) { super.onSaveInstanceState(out); mapView.onSaveInstanceState(out); }
    @Override protected void onDestroy() {
        revision++; locationRequest++; searchRequest++;
        if (locator != null) locator.destroy();
        io.shutdownNow();
        mapView.onDestroy();
        super.onDestroy();
    }
}
