package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.core.village.Village;

/** What a rule does when it fires. New action types are new implementations (Open/Closed). */
@FunctionalInterface
public interface RuleAction {

    void apply(Village village, long day);
}
