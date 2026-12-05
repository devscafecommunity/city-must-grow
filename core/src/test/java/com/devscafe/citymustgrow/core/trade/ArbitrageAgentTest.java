package com.devscafe.citymustgrow.core.trade;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import org.junit.jupiter.api.Test;

/**
 * R4.6 / R1.31: an agent that buys in one village and sells in another, a unit at a time, as long
 * as it earns. It shows how much arbitrage the market rules allow and that they bound it by
 * themselves: the spread, the reserve the village never sells, the stock the buyer wants and the
 * treasury that pays. The decision recorded in the roadmap rests on these numbers.
 */
class ArbitrageAgentTest {

    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final PriceCurve CURVE = new PriceCurve(2, 64);
    private static final Market MARKET = new Market(new PriceList(java.util.List.of(new TradeGood(IRON, 2, 64, 0))),
            MarketTerms.DEFAULT);

    /** A village's stock of the good and its treasury. */
    private static final class Town {
        long stock;
        long treasury;

        Town(long stock, long treasury) {
            this.stock = stock;
            this.treasury = treasury;
        }
    }

    /** What the agent did: units moved, emeralds earned, steps taken. */
    private record Run(long units, long profit, int steps) {
    }

    /** Buys one unit in {@code cheap} and sells it in {@code dear} while that earns, within the rules. */
    private static Run arbitrage(Town cheap, Town dear) {
        long units = 0;
        long profit = 0;
        int steps = 0;
        while (steps < 100_000) {
            steps++;
            if (MARKET.buyable(CURVE, cheap.stock, 1, Long.MAX_VALUE, 0) < 1) {
                break; // the cheap village keeps its reserve
            }
            long cost = MARKET.purchaseCost(CURVE, cheap.stock, 1, 0);
            long pay = MARKET.sellable(CURVE, dear.stock, 1, dear.treasury, 0) < 1 ? 0 : MARKET.saleValue(CURVE, dear.stock, 1, 0);
            if (pay <= cost) {
                break; // no longer worth it (or the dear village cannot pay)
            }
            cheap.stock--;
            cheap.treasury += cost;
            dear.stock++;
            dear.treasury -= pay;
            profit += pay - cost;
            units++;
        }
        return new Run(units, profit, steps);
    }

    @Test
    void selling_straight_back_to_the_same_village_always_loses() {
        long stock = 40;
        long cost = MARKET.purchaseCost(CURVE, stock, 10, 0);
        long back = MARKET.saleValue(CURVE, stock - 10, 10, 0);

        assertThat(back).isLessThan(cost);
    }

    @Test
    void two_villages_at_the_same_stock_give_the_agent_nothing() {
        var run = arbitrage(new Town(64, 500), new Town(64, 500));

        assertThat(run.units()).isZero();
        assertThat(run.profit()).isZero();
    }

    @Test
    void a_glut_next_to_a_shortage_is_worth_something_but_stops_by_itself() {
        var glut = new Town(256, 10_000);
        var scarce = new Town(0, 10_000);
        long goods = glut.stock + scarce.stock;
        long money = glut.treasury + scarce.treasury;

        var run = arbitrage(glut, scarce);

        assertThat(run.units()).isPositive().isLessThan(256);
        assertThat(run.profit()).isPositive();
        assertThat(run.steps()).isLessThan(1_000); // it ends: no infinite loop of profit
        assertThat(glut.stock + scarce.stock).isEqualTo(goods); // goods are moved, never made
        assertThat(glut.treasury + scarce.treasury + run.profit()).isEqualTo(money); // the agent's gain comes out of the villages
        assertThat(glut.stock).isGreaterThanOrEqualTo(MARKET.reserve(CURVE)); // the glut village kept its reserve
    }

    @Test
    void the_profit_is_bounded_by_what_the_buying_village_can_pay() {
        var glut = new Town(512, 10_000);
        var poor = new Town(0, 30);

        var run = arbitrage(glut, poor);

        assertThat(poor.treasury).isGreaterThanOrEqualTo(0);
        assertThat(run.profit()).isLessThanOrEqualTo(30);
    }

    @Test
    void once_the_agent_has_run_a_second_run_finds_nothing() {
        var glut = new Town(256, 10_000);
        var scarce = new Town(0, 10_000);
        arbitrage(glut, scarce);

        assertThat(arbitrage(glut, scarce).units()).isZero();
    }
}
