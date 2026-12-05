package com.devscafe.citymustgrow.core.rules;

import com.devscafe.citymustgrow.core.kernel.Ordered;
import com.devscafe.citymustgrow.core.rules.Condition.Comparison;
import com.devscafe.citymustgrow.core.rules.Expression.Operator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;

/**
 * Parser of the internal rule language.
 *
 * <pre>
 * condition  := or
 * or         := and ("or" and)*
 * and        := not ("and" not)*
 * not        := "not" not | "(" condition ")" | comparison
 * comparison := expression ("<" | "<=" | ">" | ">=" | "==" | "!=") expression
 * expression := precedence climbing over + - * / with unary minus and parentheses
 * atom       := number | metric name (letters, digits, _ . : /) | "(" expression ")"
 * </pre>
 */
public final class RuleParser {

    private static final Map<String, Operator> OPERATORS = Arrays.stream(Operator.values())
            .collect(Ordered.toMap(operator -> operator.symbol, Function.identity()));
    private static final Map<String, Comparison> COMPARISONS = Arrays.stream(Comparison.values())
            .collect(Ordered.toMap(comparison -> comparison.symbol, Function.identity()));
    private static final List<String> SYMBOLS = List.of("<=", ">=", "==", "!=", "<", ">", "+", "-", "*", "/", "(", ")");

    private enum Kind { NUMBER, NAME, SYMBOL, END }

    private record Token(Kind kind, String text, int column) {
        boolean is(String symbol) {
            return kind != Kind.NUMBER && text.equals(symbol);
        }
    }

    private final String source;
    private final List<Token> tokens;
    private int position;

    private RuleParser(String source) {
        this.source = source;
        this.tokens = tokenize(source);
    }

    public static Condition condition(String source) {
        var parser = new RuleParser(source);
        var condition = parser.parseOr();
        parser.expectEnd();
        return condition;
    }

    public static Expression expression(String source) {
        var parser = new RuleParser(source);
        var expression = parser.parseExpression(0);
        parser.expectEnd();
        return expression;
    }

    // ---- conditions -------------------------------------------------------------------------

    private Condition parseOr() {
        var left = parseAnd();
        while (accept("or")) {
            left = new Condition.Or(left, parseAnd());
        }
        return left;
    }

    private Condition parseAnd() {
        var left = parseNot();
        while (accept("and")) {
            left = new Condition.And(left, parseNot());
        }
        return left;
    }

    private Condition parseNot() {
        if (accept("not")) {
            return new Condition.Not(parseNot());
        }
        return parenthesisedCondition().orElseGet(this::parseComparison);
    }

    /** "(" may open a condition or an arithmetic group: try the condition, rewind if it is not. */
    private Optional<Condition> parenthesisedCondition() {
        int start = position;
        if (!accept("(")) {
            return Optional.empty();
        }
        try {
            var inner = parseOr();
            expect(")");
            return Optional.of(inner);
        } catch (RuleSyntaxException notACondition) {
            position = start;
            return Optional.empty();
        }
    }

    private Condition parseComparison() {
        var left = parseExpression(0);
        var token = peek();
        var comparison = COMPARISONS.get(token.text());
        if (token.kind() != Kind.SYMBOL || comparison == null) {
            throw error(token, "expected a comparison (<, <=, >, >=, ==, !=)");
        }
        position++;
        return new Condition.Compare(comparison, left, parseExpression(0));
    }

    // ---- expressions (precedence climbing) ----------------------------------------------------

    private Expression parseExpression(int minimumPrecedence) {
        var left = parseUnary();
        while (true) {
            var token = peek();
            var operator = token.kind() == Kind.SYMBOL ? OPERATORS.get(token.text()) : null;
            if (operator == null || operator.precedence < minimumPrecedence) {
                return left;
            }
            position++;
            left = new Expression.Binary(operator, left, parseExpression(operator.precedence + 1));
        }
    }

    private Expression parseUnary() {
        if (accept("-")) {
            return new Expression.Negate(parseUnary());
        }
        return parseAtom();
    }

    private Expression parseAtom() {
        var token = peek();
        if (token.kind() == Kind.NUMBER) {
            position++;
            return new Expression.Number(Double.parseDouble(token.text()));
        }
        if (token.kind() == Kind.NAME && !isKeyword(token.text())) {
            position++;
            return new Expression.Variable(token.text());
        }
        if (accept("(")) {
            var inner = parseExpression(0);
            expect(")");
            return inner;
        }
        throw error(token, "expected a number, a metric or '('");
    }

    // ---- token helpers ---------------------------------------------------------------------

    private Token peek() {
        return tokens.get(position);
    }

    private boolean accept(String text) {
        if (peek().is(text)) {
            position++;
            return true;
        }
        return false;
    }

    private void expect(String text) {
        if (!accept(text)) {
            throw error(peek(), "expected '" + text + "'");
        }
    }

    private void expectEnd() {
        if (peek().kind() != Kind.END) {
            throw error(peek(), "unexpected '" + peek().text() + "'");
        }
    }

    private RuleSyntaxException error(Token token, String problem) {
        var detail = token.kind() == Kind.END ? problem + " but input ended" : problem;
        return new RuleSyntaxException(source, token.column(), detail);
    }

    private static boolean isKeyword(String name) {
        return name.equals("and") || name.equals("or") || name.equals("not");
    }

    // ---- tokenizer ---------------------------------------------------------------------------

    private static List<Token> tokenize(String source) {
        var tokens = new ArrayList<Token>();
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            int start = i;
            if (Character.isDigit(c)) {
                i = scan(source, i, ch -> Character.isDigit(ch) || ch == '.');
                tokens.add(new Token(Kind.NUMBER, source.substring(start, i), start));
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                i = scan(source, i, RuleParser::isNameChar);
                tokens.add(new Token(Kind.NAME, source.substring(start, i), start));
                continue;
            }
            var symbol = SYMBOLS.stream().filter(s -> source.startsWith(s, start)).findFirst()
                    .orElseThrow(() -> new RuleSyntaxException(source, start, "unexpected character '" + c + "'"));
            tokens.add(new Token(Kind.SYMBOL, symbol, start));
            i += symbol.length();
        }
        tokens.add(new Token(Kind.END, "", source.length()));
        return tokens;
    }

    private static boolean isNameChar(int c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == ':' || c == '/';
    }

    private static int scan(String source, int from, IntPredicate accept) {
        int i = from;
        while (i < source.length() && accept.test(source.charAt(i))) {
            i++;
        }
        return i;
    }
}
