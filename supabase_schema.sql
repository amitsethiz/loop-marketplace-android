-- =============================================================================
-- Loop Marketplace — Supabase Schema
-- Run this entire script in the Supabase SQL Editor:
-- https://supabase.com/dashboard/project/pyjifpduphdphdtqxkpi/sql/new
-- =============================================================================

-- ── PRODUCTS TABLE ──────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS public.products (
    id                    TEXT PRIMARY KEY,
    title                 TEXT NOT NULL,
    description           TEXT NOT NULL DEFAULT '',
    price                 DOUBLE PRECISION NOT NULL DEFAULT 0,
    currency              TEXT NOT NULL DEFAULT 'CAD',
    condition             TEXT NOT NULL DEFAULT 'USED',
    distance_miles        DOUBLE PRECISION NOT NULL DEFAULT 0,
    latitude              DOUBLE PRECISION,
    longitude             DOUBLE PRECISION,
    image_urls            TEXT[] NOT NULL DEFAULT '{}',

    -- Seller snapshot (denormalised — avoids a join on every query)
    seller_id             TEXT NOT NULL,
    seller_name           TEXT NOT NULL DEFAULT '',
    seller_rating         DOUBLE PRECISION NOT NULL DEFAULT 5.0,
    seller_review_count   INTEGER NOT NULL DEFAULT 0,
    seller_avatar_url     TEXT NOT NULL DEFAULT '',
    seller_phone          TEXT NOT NULL DEFAULT '',
    seller_member_since   TEXT NOT NULL DEFAULT 'Member on Loop',

    -- Delivery options
    delivery_pickup        BOOLEAN NOT NULL DEFAULT TRUE,
    delivery_doorstep_free BOOLEAN NOT NULL DEFAULT FALSE,
    delivery_doorstep_fee  INTEGER,

    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ── MESSAGES TABLE ───────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS public.messages (
    id          TEXT PRIMARY KEY,
    product_id  TEXT NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
    sender_id   TEXT NOT NULL,
    sender_name TEXT NOT NULL DEFAULT '',
    text        TEXT NOT NULL DEFAULT '',
    image_url   TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ── ROW LEVEL SECURITY ───────────────────────────────────────────────────────
ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;

-- Products: anyone can browse; only the authenticated seller_id can insert their own
CREATE POLICY "Anyone can view products"
    ON public.products FOR SELECT USING (TRUE);

CREATE POLICY "Authenticated users can post listings"
    ON public.products FOR INSERT
    WITH CHECK (auth.uid()::TEXT = seller_id);

-- Messages: anyone can read; authenticated users can send
CREATE POLICY "Anyone can view messages"
    ON public.messages FOR SELECT USING (TRUE);

CREATE POLICY "Authenticated users can send messages"
    ON public.messages FOR INSERT
    WITH CHECK (auth.uid() IS NOT NULL);

-- ── REALTIME ─────────────────────────────────────────────────────────────────
-- Enable real-time delivery for both tables so the Android app receives
-- INSERT events immediately without polling.
ALTER PUBLICATION supabase_realtime ADD TABLE public.products;
ALTER PUBLICATION supabase_realtime ADD TABLE public.messages;

-- ── STORAGE BUCKET ───────────────────────────────────────────────────────────
-- Create the public bucket for listing and chat images.
INSERT INTO storage.buckets (id, name, public)
VALUES ('listing-images', 'listing-images', TRUE)
ON CONFLICT (id) DO NOTHING;

-- Allow anyone to read images (public bucket)
CREATE POLICY "Public read images"
    ON storage.objects FOR SELECT
    USING (bucket_id = 'listing-images');

-- Allow authenticated users to upload images
CREATE POLICY "Authenticated users can upload images"
    ON storage.objects FOR INSERT
    WITH CHECK (bucket_id = 'listing-images' AND auth.uid() IS NOT NULL);

-- ── INDEXES ──────────────────────────────────────────────────────────────────
CREATE INDEX IF NOT EXISTS idx_products_seller_id ON public.products(seller_id);
CREATE INDEX IF NOT EXISTS idx_products_created_at ON public.products(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_messages_product_id ON public.messages(product_id);
CREATE INDEX IF NOT EXISTS idx_messages_created_at ON public.messages(created_at ASC);

-- =============================================================================
-- Schema complete. Your Loop backend is ready.
-- =============================================================================
