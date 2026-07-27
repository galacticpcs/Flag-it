package com.galactic.flagit;

public record Report(int id, String reporter, String reported, String reason,
                     String category, String status, String timestamp) {
}
