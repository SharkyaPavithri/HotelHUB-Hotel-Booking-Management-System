package com.hotelhub.service;

import java.util.Map;

public final class CatalogImages {

    private static final Map<String, String> ROOMS = Map.ofEntries(
            Map.entry("101", "/static/images/hh-room-101-single-a4c8e2.jpg"),
            Map.entry("102", "/static/images/hh-room-102-single-b6d0f3.jpg"),
            Map.entry("201", "/static/images/hh-room-201-double-c1e9a7.jpg"),
            Map.entry("202", "/static/images/hh-room-202-double-d2f4b8.jpg"),
            Map.entry("203", "/static/images/hh-room-203-double-e5a7c9.jpg"),
            Map.entry("301", "/static/images/hh-room-301-deluxe-f8b2d1.jpg"),
            Map.entry("302", "/static/images/hh-room-302-seaview-1a9c4e.jpg"),
            Map.entry("401", "/static/images/hh-room-401-suite-2b0d5f.jpg"),
            Map.entry("402", "/static/images/hh-room-402-suite-3c1e60.jpg"),
            Map.entry("501", "/static/images/hh-room-501-family-4d2f71.jpg"));

    private static final Map<String, String> VENUES = Map.of(
            "Grand Ballroom", "/static/images/hh-venue-ballroom-7a52a4.jpg",
            "Garden Pavilion", "/static/images/hh-venue-garden-8b63b5.jpg",
            "Meeting Room A", "/static/images/hh-venue-meeting-9c74c6.jpg");

    private CatalogImages() {
    }

    public static String room(String roomNumber) {
        return ROOMS.get(roomNumber);
    }

    public static String venue(String venueName) {
        return VENUES.get(venueName);
    }
}
