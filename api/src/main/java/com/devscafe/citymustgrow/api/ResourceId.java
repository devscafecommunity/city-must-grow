package com.devscafe.citymustgrow.api;

import java.util.Comparator;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Namespaced identifier ({@code namespace:path}) with the same syntax as vanilla resource
 * locations, but free of any Minecraft dependency so the simulation core can use it.
 */
public record ResourceId(String namespace, String path) implements Comparable<ResourceId> {

    public static final String DEFAULT_NAMESPACE = "minecraft";

    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
    private static final Comparator<ResourceId> ORDER =
            Comparator.comparing(ResourceId::namespace).thenComparing(ResourceId::path);

    public ResourceId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        require(NAMESPACE.matcher(namespace).matches(), "invalid namespace", namespace);
        require(PATH.matcher(path).matches(), "invalid path", path);
    }

    public static ResourceId of(String namespace, String path) {
        return new ResourceId(namespace, path);
    }

    /** Parses {@code namespace:path}; a bare {@code path} uses the {@code minecraft} namespace. */
    public static ResourceId parse(String raw) {
        Objects.requireNonNull(raw, "raw");
        int colon = raw.indexOf(':');
        return colon < 0
                ? new ResourceId(DEFAULT_NAMESPACE, raw)
                : new ResourceId(raw.substring(0, colon), raw.substring(colon + 1));
    }

    @Override
    public int compareTo(ResourceId other) {
        return ORDER.compare(this, other);
    }

    @Override
    public String toString() {
        return namespace + ':' + path;
    }

    private static void require(boolean valid, String message, String value) {
        if (!valid) {
            throw new IllegalArgumentException(message + ": '" + value + "'");
        }
    }
}
