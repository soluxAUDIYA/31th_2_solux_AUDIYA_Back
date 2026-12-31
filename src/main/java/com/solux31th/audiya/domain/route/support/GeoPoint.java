package com.solux31th.audiya.domain.route.support;

import java.math.BigDecimal;

// 위경도 좌표 (WGS84)
public record GeoPoint(double lat, double lng) {

    public static GeoPoint of(BigDecimal lat, BigDecimal lng) {
        return new GeoPoint(lat.doubleValue(), lng.doubleValue());
    }
}
