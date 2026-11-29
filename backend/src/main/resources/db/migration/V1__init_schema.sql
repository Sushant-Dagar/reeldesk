CREATE TABLE app_user (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    CONSTRAINT uk_app_user_email UNIQUE (email)
);

CREATE TABLE category (
    id   BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    slug VARCHAR(80) NOT NULL,
    CONSTRAINT uk_category_slug UNIQUE (slug)
);

CREATE TABLE title (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    slug            VARCHAR(160) NOT NULL,
    name            VARCHAR(160) NOT NULL,
    description     TEXT,
    type            VARCHAR(20)  NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    release_year    INT,
    maturity_rating VARCHAR(10),
    poster_url      VARCHAR(500),
    category_id     BIGINT,
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    published_at    DATETIME(6),
    CONSTRAINT uk_title_slug UNIQUE (slug),
    CONSTRAINT fk_title_category FOREIGN KEY (category_id) REFERENCES category (id)
);

CREATE TABLE episode (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    title_id         BIGINT       NOT NULL,
    season_number    INT          NOT NULL,
    episode_number   INT          NOT NULL,
    name             VARCHAR(160) NOT NULL,
    duration_seconds INT          NOT NULL,
    stream_path      VARCHAR(500) NOT NULL,
    CONSTRAINT uk_episode_number UNIQUE (title_id, season_number, episode_number),
    CONSTRAINT fk_episode_title FOREIGN KEY (title_id) REFERENCES title (id) ON DELETE CASCADE
);
