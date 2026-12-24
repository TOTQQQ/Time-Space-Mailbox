package com.timespace.mailbox;

public class LocationPayload {
    public Double currentLat;
    public Double currentLng;
    public Double accuracy;
    public Long locationTime;
    public String coordinateType = "GCJ02";

    public LocationPayload() {}

    public LocationPayload(double lat, double lng, double accuracy, long time) {
        this.currentLat = lat;
        this.currentLng = lng;
        this.accuracy = accuracy;
        this.locationTime = time;
        this.coordinateType = "GCJ02";
    }

    public boolean isValid() {
        return currentLat != null && currentLng != null
                && accuracy != null && accuracy > 0 && accuracy <= 50.0
                && locationTime != null;
    }
}