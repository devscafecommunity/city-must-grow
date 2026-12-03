package com.devscafe.citymustgrow.core.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RuleBookTest {

    private static Rule rule(String id, String when) {
        return new Rule(ResourceId.parse(id), RuleParser.condition(when), List.of(), 0, 0);
    }

    @Test
    void reports_the_unknown_metrics_of_a_single_rule() {
        assertThat(RuleBook.problem(rule("x:bad", "mood < 2 and zeal > 1"), VillageMetrics::isKnown))
                .hasValue("rule x:bad reads unknown metrics: mood, zeal");
        assertThat(RuleBook.problem(rule("x:good", "population > 1"), VillageMetrics::isKnown)).isEmpty();
    }

    @Test
    void of_valid_keeps_good_rules_and_reports_bad_ones() {
        var problems = new ArrayList<String>();

        var book = RuleBook.ofValid(List.of(rule("x:bad", "mood < 2"), rule("x:good", "population > 1")),
                VillageMetrics::isKnown, problems::add);

        assertThat(book.rules()).extracting(Rule::id).containsExactly(ResourceId.parse("x:good"));
        assertThat(problems).containsExactly("rule x:bad reads unknown metrics: mood");
    }
}
