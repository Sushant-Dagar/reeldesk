package com.reeldesk.bootstrap;

import com.reeldesk.config.ReelDeskProperties;
import com.reeldesk.domain.*;
import com.reeldesk.repo.AppUserRepository;
import com.reeldesk.repo.CategoryRepository;
import com.reeldesk.repo.TitleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/** Creates the first admin from env vars, and optionally a small demo catalog for local runs. */
@Component
public class DataBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataBootstrap.class);

    private final ReelDeskProperties properties;
    private final AppUserRepository users;
    private final CategoryRepository categories;
    private final TitleRepository titles;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public DataBootstrap(ReelDeskProperties properties, AppUserRepository users, CategoryRepository categories,
                         TitleRepository titles, PasswordEncoder passwordEncoder, Clock clock) {
        this.properties = properties;
        this.users = users;
        this.categories = categories;
        this.titles = titles;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var admin = properties.admin();
        if (admin != null && notBlank(admin.email()) && notBlank(admin.password())
                && !users.existsByEmailIgnoreCase(admin.email())) {
            users.save(new AppUser(admin.email().toLowerCase(), passwordEncoder.encode(admin.password()),
                    "Admin", Role.ADMIN, clock.instant()));
            log.info("Created admin account {}", admin.email());
        }
        if (properties.seedDemo() && titles.count() == 0) {
            seedDemoCatalog();
        }
    }

    private void seedDemoCatalog() {
        Instant now = clock.instant();
        Category drama = categories.save(new Category("Drama", "drama"));
        Category docs = categories.save(new Category("Documentary", "documentary"));
        categories.save(new Category("Kids", "kids"));

        Title film = new Title("big-buck-bunny", "Big Buck Bunny", TitleType.MOVIE, now);
        film.setDescription("Open-source animated short from the Blender Foundation, used here as demo HLS content.");
        film.setReleaseYear(2008);
        film.setMaturityRating("U");
        film.setPosterUrl("https://picsum.photos/seed/bunny/400/600");
        film.setCategory(drama);
        // Public Mux test stream, so the player works without a private CDN.
        film.addEpisode(new Episode(1, 1, "Big Buck Bunny", 596, "x36xhzz/x36xhzz.m3u8"));
        film.publish(now);
        titles.save(film);

        Title series = new Title("open-movie-originals", "Open Movie Originals", TitleType.SERIES, now);
        series.setDescription("A draft series waiting for artwork. It stays hidden from the public catalog.");
        series.setReleaseYear(2024);
        series.setMaturityRating("U/A 7+");
        series.setCategory(docs);
        series.addEpisode(new Episode(1, 1, "Pilot", 1320, "x36xhzz/x36xhzz.m3u8"));
        titles.save(series);
        log.info("Seeded demo catalog");
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
