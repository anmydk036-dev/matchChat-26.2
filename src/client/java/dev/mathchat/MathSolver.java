package dev.mathchat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Tiny math-expression evaluator. Has no Minecraft dependencies on purpose,
 * so it behaves identically on every Minecraft version.
 *
 * Supports: + - * / % ^ (and ** ), x X × ÷ as multiply/divide, parentheses,
 * decimals, Arabic-Indic digits, and a trailing "=" or "?" / "؟".
 * A message only counts as an equation if it contains at least one binary operator.
 */
public final class MathSolver {
    private static final int MAX_LENGTH = 120;
    private static final double MAX_ABS = 1e15;

    private final String s;
    private int pos;
    private boolean usedOperator;

    private MathSolver(String s) {
        this.s = s;
    }

    /** Returns the answer as text, or empty if the message is not a (valid) equation. */
    public static Optional<String> solve(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String t = normalize(raw);
        if (t.isEmpty() || t.length() > MAX_LENGTH) {
            return Optional.empty();
        }
        try {
            MathSolver p = new MathSolver(t);
            double v = p.parseExpression();
            p.skipSpaces();
            if (p.pos != t.length() || !p.usedOperator) {
                return Optional.empty();
            }
            if (Double.isNaN(v) || Double.isInfinite(v) || Math.abs(v) >= MAX_ABS) {
                return Optional.empty();
            }
            return Optional.of(format(v));
        } catch (ArithmeticException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static String normalize(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (char c : raw.toCharArray()) {
            if (c >= '\u0660' && c <= '\u0669') {          // Arabic-Indic digits
                sb.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {   // Extended Arabic-Indic digits
                sb.append((char) ('0' + (c - '\u06F0')));
            } else {
                switch (c) {
                    case '×', 'x', 'X' -> sb.append('*');
                    case '÷' -> sb.append('/');
                    case '−', '–' -> sb.append('-');
                    case '٫' -> sb.append('.');
                    default -> sb.append(c);
                }
            }
        }
        String t = sb.toString().replace("**", "^").trim();
        // drop trailing "=" / "?" / "؟" / spaces: "6 x 4 = ?" -> "6 * 4"
        int end = t.length();
        while (end > 0) {
            char c = t.charAt(end - 1);
            if (c == '=' || c == '?' || c == '\u061F' || Character.isWhitespace(c)) {
                end--;
            } else {
                break;
            }
        }
        return t.substring(0, end);
    }

    private static String format(double v) {
        String r = BigDecimal.valueOf(v).setScale(6, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
        return r.equals("-0") ? "0" : r;
    }

    // expr := term (('+' | '-') term)*
    private double parseExpression() {
        double v = parseTerm();
        while (true) {
            skipSpaces();
            if (match('+')) {
                usedOperator = true;
                v += parseTerm();
            } else if (match('-')) {
                usedOperator = true;
                v -= parseTerm();
            } else {
                return v;
            }
        }
    }

    // term := unary (('*' | '/' | '%') unary)*
    private double parseTerm() {
        double v = parseUnary();
        while (true) {
            skipSpaces();
            if (match('*')) {
                usedOperator = true;
                v *= parseUnary();
            } else if (match('/')) {
                usedOperator = true;
                double d = parseUnary();
                if (d == 0) {
                    throw new ArithmeticException("division by zero");
                }
                v /= d;
            } else if (match('%')) {
                usedOperator = true;
                double d = parseUnary();
                if (d == 0) {
                    throw new ArithmeticException("modulo by zero");
                }
                v %= d;
            } else {
                return v;
            }
        }
    }

    // unary := ('-' | '+') unary | power
    private double parseUnary() {
        skipSpaces();
        if (match('-')) {
            return -parseUnary();
        }
        if (match('+')) {
            return parseUnary();
        }
        return parsePower();
    }

    // power := atom ('^' unary)?   (right-associative)
    private double parsePower() {
        double base = parseAtom();
        skipSpaces();
        if (match('^')) {
            usedOperator = true;
            double exp = parseUnary();
            if (Math.abs(exp) > 1000) {
                throw new ArithmeticException("exponent too large");
            }
            return Math.pow(base, exp);
        }
        return base;
    }

    // atom := number | '(' expr ')'
    private double parseAtom() {
        skipSpaces();
        if (match('(')) {
            double v = parseExpression();
            skipSpaces();
            if (!match(')')) {
                throw new IllegalArgumentException("missing )");
            }
            return v;
        }
        int start = pos;
        boolean dot = false;
        while (pos < s.length()) {
            char c = s.charAt(pos);
            if (c >= '0' && c <= '9') {
                pos++;
            } else if (c == '.' && !dot) {
                dot = true;
                pos++;
            } else {
                break;
            }
        }
        if (start == pos || (pos - start == 1 && dot)) {
            throw new IllegalArgumentException("number expected");
        }
        return Double.parseDouble(s.substring(start, pos));
    }

    private boolean match(char c) {
        if (pos < s.length() && s.charAt(pos) == c) {
            pos++;
            return true;
        }
        return false;
    }

    private void skipSpaces() {
        while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
            pos++;
        }
    }
}
