package com.bprr.lms.media.internal;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "media_renditions")
class Rendition {
    @Id
    private UUID id;
    @Column(name = "asset_id")
    private UUID assetId;
    private String name;
    private int width;
    private int height;
    @Column(name = "video_bitrate_kbps")
    private int videoBitrateKbps;
    @Column(name = "audio_bitrate_kbps")
    private int audioBitrateKbps;
    @Column(name = "playlist_key")
    private String playlistKey;

    protected Rendition() {}

    Rendition(UUID id, UUID assetId, String name, int width, int height, int vKbps, int aKbps, String playlistKey) {
        this.id = id;
        this.assetId = assetId;
        this.name = name;
        this.width = width;
        this.height = height;
        this.videoBitrateKbps = vKbps;
        this.audioBitrateKbps = aKbps;
        this.playlistKey = playlistKey;
    }

    String getName() { return name; }
    int getWidth() { return width; }
    int getHeight() { return height; }
    int getVideoBitrateKbps() { return videoBitrateKbps; }
}
