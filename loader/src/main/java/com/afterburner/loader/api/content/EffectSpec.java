package com.afterburner.loader.api.content;

import java.util.ArrayList;
import java.util.List;

public final class EffectSpec {
    public String name;
    public String category = "beneficial";
    public int color = 0x7F7FFF;
    public String icon;
    public int interval = 20;
    public boolean instant;
    public List<AttributeEntry> attributes = new ArrayList<>();

    public EffectSpec() {}

    public static final class AttributeEntry {
        public String attribute;
        public double amount;
        public String operation = "add_value";

        public AttributeEntry() {}

        public AttributeEntry(final String attribute, final double amount, final String operation) {
            this.attribute = attribute;
            this.amount = amount;
            this.operation = operation;
        }
    }
}
