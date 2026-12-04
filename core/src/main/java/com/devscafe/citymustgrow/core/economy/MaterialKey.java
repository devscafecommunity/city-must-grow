package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/** What a cost is paid with: one specific item, or any item of a tag ({@code #minecraft:logs}). */
public sealed interface MaterialKey extends Comparable<MaterialKey> permits MaterialKey.Item, MaterialKey.Tag {

    ResourceId id();

    record Item(ResourceId id) implements MaterialKey {

        public Item {
            Objects.requireNonNull(id, "id");
        }

        @Override
        public String toString() {
            return id.toString();
        }
    }

    record Tag(ResourceId id) implements MaterialKey {

        public Tag {
            Objects.requireNonNull(id, "id");
        }

        @Override
        public String toString() {
            return "#" + id;
        }
    }

    static MaterialKey parse(String raw) {
        return raw.startsWith("#") ? new Tag(ResourceId.parse(raw.substring(1))) : new Item(ResourceId.parse(raw));
    }

    @Override
    default int compareTo(MaterialKey other) {
        return toString().compareTo(other.toString());
    }
}
