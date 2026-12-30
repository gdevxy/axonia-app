package dev.axonia.ring.adapter.in.web;

import dev.axonia.ring.domain.Ring;

/** One person and the ring they wear. */
record WornRing(String subject, Ring ring) {
}
