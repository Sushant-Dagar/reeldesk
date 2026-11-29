package com.reeldesk.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "title")
public class Title {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 160)
    private String slug;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TitleType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TitleStatus status = TitleStatus.DRAFT;

    @Column(name = "release_year")
    private Integer releaseYear;

    @Column(name = "maturity_rating", length = 10)
    private String maturityRating;

    @Column(name = "poster_url", length = 500)
    private String posterUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @OneToMany(mappedBy = "title", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seasonNumber ASC, episodeNumber ASC")
    private List<Episode> episodes = new ArrayList<>();

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected Title() {
    }

    public Title(String slug, String name, TitleType type, Instant now) {
        this.slug = slug;
        this.name = name;
        this.type = type;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void addEpisode(Episode episode) {
        episodes.add(episode);
        episode.attachTo(this);
    }

    public void publish(Instant now) {
        this.status = TitleStatus.PUBLISHED;
        if (this.publishedAt == null) {
            this.publishedAt = now;
        }
        this.updatedAt = now;
    }

    public void unpublish(Instant now) {
        this.status = TitleStatus.DRAFT;
        this.updatedAt = now;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public TitleType getType() { return type; }
    public void setType(TitleType type) { this.type = type; }
    public TitleStatus getStatus() { return status; }
    public Integer getReleaseYear() { return releaseYear; }
    public void setReleaseYear(Integer releaseYear) { this.releaseYear = releaseYear; }
    public String getMaturityRating() { return maturityRating; }
    public void setMaturityRating(String maturityRating) { this.maturityRating = maturityRating; }
    public String getPosterUrl() { return posterUrl; }
    public void setPosterUrl(String posterUrl) { this.posterUrl = posterUrl; }
    public Category getCategory() { return category; }
    public void setCategory(Category category) { this.category = category; }
    public List<Episode> getEpisodes() { return episodes; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getPublishedAt() { return publishedAt; }
}
