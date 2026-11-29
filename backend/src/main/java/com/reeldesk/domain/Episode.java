package com.reeldesk.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "episode")
public class Episode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "title_id", nullable = false)
    private Title title;

    @Column(name = "season_number", nullable = false)
    private int seasonNumber;

    @Column(name = "episode_number", nullable = false)
    private int episodeNumber;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(name = "duration_seconds", nullable = false)
    private int durationSeconds;

    /** Path of the HLS master playlist relative to the CDN origin, e.g. "titles/42/s1e1/master.m3u8". */
    @Column(name = "stream_path", nullable = false, length = 500)
    private String streamPath;

    protected Episode() {
    }

    public Episode(int seasonNumber, int episodeNumber, String name, int durationSeconds, String streamPath) {
        this.seasonNumber = seasonNumber;
        this.episodeNumber = episodeNumber;
        this.name = name;
        this.durationSeconds = durationSeconds;
        this.streamPath = streamPath;
    }

    void attachTo(Title title) {
        this.title = title;
    }

    public Long getId() { return id; }
    public Title getTitle() { return title; }
    public int getSeasonNumber() { return seasonNumber; }
    public int getEpisodeNumber() { return episodeNumber; }
    public String getName() { return name; }
    public int getDurationSeconds() { return durationSeconds; }
    public String getStreamPath() { return streamPath; }
}
