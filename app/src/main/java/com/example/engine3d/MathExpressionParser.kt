package com.example.engine3d

import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Safe recursive-descent mathematical expression parser & evaluator.
 * Never uses eval() or arbitrary code execution.
 * Supports:
 * - Operators: +, -, *, /, ^, unary +/-, parentheses
 * - Constants: PI, E
 * - Variables: x, y, r, phi, theta, u, v, t
 * - Functions: sin, cos, tan, sqrt, abs, exp, log, ln, asin, acos, atan, sinh, cosh
 */
object MathExpressionParser {

    sealed interface Expr {
        fun eval(vars: MathVars): Double
    }

    data class MathVars(
        val x: Double = 0.0,
        val y: Double = 0.0,
        val r: Double = 0.0,
        val phi: Double = 0.0,
        val theta: Double = 0.0,
        val u: Double = 0.0,
        val v: Double = 0.0,
        val t: Double = 0.0
    )

    private data class ConstExpr(val value: Double) : Expr {
        override fun eval(vars: MathVars): Double = value
    }

    private data class VarExpr(val name: String) : Expr {
        override fun eval(vars: MathVars): Double = when (name) {
            "x" -> vars.x
            "y" -> vars.y
            "r" -> vars.r
            "phi" -> vars.phi
            "theta" -> vars.theta
            "u" -> vars.u
            "v" -> vars.v
            "t" -> vars.t
            else -> 0.0
        }
    }

    private data class UnaryNegExpr(val inner: Expr) : Expr {
        override fun eval(vars: MathVars): Double = -inner.eval(vars)
    }

    private data class BinOpExpr(val op: Char, val left: Expr, val right: Expr) : Expr {
        override fun eval(vars: MathVars): Double {
            val l = left.eval(vars)
            val r = right.eval(vars)
            val res = when (op) {
                '+' -> l + r
                '-' -> l - r
                '*' -> l * r
                '/' -> if (abs(r) < 1e-7) 0.0 else l / r
                '^' -> l.pow(r)
                else -> 0.0
            }
            return if (res.isFinite()) res else 0.0
        }
    }

    private data class FuncExpr(val name: String, val arg: Expr) : Expr {
        override fun eval(vars: MathVars): Double {
            val a = arg.eval(vars)
            val res = when (name) {
                "sin" -> sin(a)
                "cos" -> cos(a)
                "tan" -> tan(a).coerceIn(-10.0, 10.0)
                "sqrt" -> if (a < 0.0) 0.0 else sqrt(a)
                "abs" -> abs(a)
                "exp" -> exp(a.coerceIn(-20.0, 20.0))
                "log" -> if (a <= 1e-7) 0.0 else log10(a)
                "ln" -> if (a <= 1e-7) 0.0 else ln(a)
                "asin" -> asin(a.coerceIn(-1.0, 1.0))
                "acos" -> acos(a.coerceIn(-1.0, 1.0))
                "atan" -> atan(a)
                "sinh" -> sinh(a.coerceIn(-10.0, 10.0))
                "cosh" -> cosh(a.coerceIn(-10.0, 10.0))
                else -> 0.0
            }
            return if (res.isFinite()) res else 0.0
        }
    }

    private val SUPPORTED_VARS = setOf("x", "y", "r", "phi", "theta", "u", "v", "t")
    private val SUPPORTED_FUNCS = setOf("sin", "cos", "tan", "sqrt", "abs", "exp", "log", "ln", "asin", "acos", "atan", "sinh", "cosh")

    fun parse(rawExpression: String): Result<Expr> {
        val clean = rawExpression.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("Formula cannot be empty."))
        }
        return runCatching {
            val parser = RecursiveParser(clean)
            val expr = parser.parseExpression()
            parser.skipWhitespace()
            if (!parser.isEnd()) {
                throw IllegalArgumentException("Unexpected token at position ${parser.pos}: '${clean.substring(parser.pos)}'")
            }
            expr
        }
    }

    fun safeEval(expr: Expr?, vars: MathVars): Float {
        if (expr == null) return 0f
        val v = expr.eval(vars)
        return if (v.isFinite()) v.toFloat().coerceIn(-8f, 8f) else 0f
    }

    private class RecursiveParser(private val src: String) {
        var pos: Int = 0

        fun isEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        fun parseExpression(): Expr {
            var left = parseTerm()
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c == '+' || c == '-') {
                    pos++
                    val right = parseTerm()
                    left = BinOpExpr(c, left, right)
                } else {
                    break
                }
            }
            return left
        }

        private fun parseTerm(): Expr {
            var left = parsePower()
            while (true) {
                skipWhitespace()
                val c = peek()
                if (c == '*' || c == '/') {
                    pos++
                    val right = parsePower()
                    left = BinOpExpr(c, left, right)
                } else {
                    break
                }
            }
            return left
        }

        private fun parsePower(): Expr {
            val base = parseUnary()
            skipWhitespace()
            if (peek() == '^') {
                pos++
                val exp = parsePower() // right-associative
                return BinOpExpr('^', base, exp)
            }
            return base
        }

        private fun parseUnary(): Expr {
            skipWhitespace()
            return when (peek()) {
                '+' -> {
                    pos++
                    parseUnary()
                }
                '-' -> {
                    pos++
                    UnaryNegExpr(parseUnary())
                }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Expr {
            skipWhitespace()
            val c = peek()
            if (c == '(') {
                pos++
                val inner = parseExpression()
                skipWhitespace()
                if (peek() != ')') {
                    throw IllegalArgumentException("Missing closing ')' at position $pos")
                }
                pos++
                return inner
            }
            if (c.isDigit() || c == '.') {
                return parseNumber()
            }
            if (c.isLetter() || c == '_') {
                val ident = parseIdentifier()
                val lower = ident.lowercase()
                skipWhitespace()
                if (peek() == '(') {
                    if (lower !in SUPPORTED_FUNCS) {
                        throw IllegalArgumentException("Unknown function '$ident'.")
                    }
                    pos++
                    val arg = parseExpression()
                    skipWhitespace()
                    if (peek() != ')') {
                        throw IllegalArgumentException("Missing ')' after '$ident('.")
                    }
                    pos++
                    return FuncExpr(lower, arg)
                }
                return when (lower) {
                    "pi" -> ConstExpr(PI)
                    "e" -> ConstExpr(E)
                    in SUPPORTED_VARS -> VarExpr(lower)
                    else -> throw IllegalArgumentException("Unknown variable or constant '$ident'.")
                }
            }
            throw IllegalArgumentException("Invalid character '$c' at position $pos.")
        }

        private fun parseNumber(): Expr {
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            val numStr = src.substring(start, pos)
            val value = numStr.toDoubleOrNull()
                ?: throw IllegalArgumentException("Invalid number '$numStr'.")
            return ConstExpr(value)
        }

        private fun parseIdentifier(): String {
            val start = pos
            while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
            return src.substring(start, pos)
        }
    }
}
