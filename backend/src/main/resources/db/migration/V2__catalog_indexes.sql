-- Public catalog query: WHERE status = 'PUBLISHED' ORDER BY published_at DESC
CREATE INDEX idx_title_status_published ON title (status, published_at);
-- Admin list: ORDER BY updated_at DESC
CREATE INDEX idx_title_updated ON title (updated_at);
