package com.example.engine

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.random.Random

/**
 * Deterministic offline expression evaluator for Workshop formulas, property bindings,
 * rule conditions, and action arguments.
 *
 * Supported syntax:
 * - Leading '=' is optional (e.g. "=Price.value * Qty.value")
 * - String literals in double quotes: "Record saved"
 * - Object property lookups by object name or id: `Name field.value`, `Score.value`, `Player.x`
 * - Built-in globals: `Current date`, `Current time`
 * - Built-in functions:
 *     currentDate(), currentTime(), count(Table), sum(Table.Field), avg(Table.Field),
 *     min(a, b), max(a, b), round(x), abs(x), random(min, max)
 * - Arithmetic: +, -, *, /, %, parentheses
 * - String concatenation with '+' when either side is non-numeric text
 */
object ExpressionEvaluator {

  data class EvalContext(
    val objects: List<WorkshopObject>,
    val tables: List<DataTypeSchema>,
    val records: List<DataRecord>,
    val variables: Map<String, String>,
    val kvStore: Map<String, String> = emptyMap(),
  )

  fun evaluateString(raw: String, ctx: EvalContext): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val expr = if (trimmed.startsWith("=")) trimmed.substring(1).trim() else trimmed
    val result = evaluateInternal(expr, ctx)
    return formatValue(result)
  }

  fun evaluateNumber(raw: String, ctx: EvalContext, fallback: Double = 0.0): Double {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return fallback
    val expr = if (trimmed.startsWith("=")) trimmed.substring(1).trim() else trimmed
    val result = evaluateInternal(expr, ctx)
    return when (result) {
      is Double -> result
      is String -> result.toDoubleOrNull() ?: fallback
      else -> fallback
    }
  }

  fun evaluateCondition(cond: RuleCondition, ctx: EvalContext): Boolean {
    val leftStr = evaluateString(cond.leftExpr, ctx)
    if (cond.op == ConditionOp.IS_NOT_EMPTY) {
      return leftStr.isNotBlank()
    }
    val rightStr = evaluateString(cond.rightExpr, ctx)
    val leftNum = leftStr.toDoubleOrNull()
    val rightNum = rightStr.toDoubleOrNull()

    return when (cond.op) {
      ConditionOp.EQUALS ->
        if (leftNum != null && rightNum != null) abs(leftNum - rightNum) < 1e-9
        else leftStr.equals(rightStr, ignoreCase = true)
      ConditionOp.NOT_EQUALS ->
        if (leftNum != null && rightNum != null) abs(leftNum - rightNum) >= 1e-9
        else !leftStr.equals(rightStr, ignoreCase = true)
      ConditionOp.GREATER_THAN -> (leftNum ?: 0.0) > (rightNum ?: 0.0)
      ConditionOp.LESS_THAN -> (leftNum ?: 0.0) < (rightNum ?: 0.0)
      ConditionOp.CONTAINS -> leftStr.contains(rightStr, ignoreCase = true)
      ConditionOp.IS_NOT_EMPTY -> leftStr.isNotBlank()
      ConditionOp.IS_TRUE -> leftStr.equals("true",true) || leftStr == "1"
    }
  }

  private fun evaluateInternal(expr: String, ctx: EvalContext): Any {
    if (expr.isEmpty()) return ""
    val tokens = tokenize(expr)
    if (tokens.isEmpty()) return ""
    val parser = Parser(tokens, ctx)
    return parser.parseExpression()
  }

  private fun formatValue(value: Any): String =
    when (value) {
      is Double ->
        if (value.isNaN() || value.isInfinite()) "0"
        else java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
      else -> value.toString()
    }

  private sealed class Token {
    data class Num(val value: Double) : Token()

    data class Str(val value: String) : Token()

    data class Ident(val text: String) : Token()

    data class Op(val ch: Char) : Token()

    data object LParen : Token()

    data object RParen : Token()

    data object Comma : Token()
  }

  private fun tokenize(input: String): List<Token> {
    val out = mutableListOf<Token>()
    var i = 0
    while (i < input.length) {
      val c = input[i]
      when {
        c.isWhitespace() -> i++
        c == '"' || c == '\'' -> {
          val quote = c
          i++
          val sb = StringBuilder()
          while (i < input.length && input[i] != quote) {
            if (input[i] == '\\' && i + 1 < input.length) {
              val esc = input[i + 1]
              sb.append(
                when (esc) {
                  'n' -> '\n'
                  't' -> '\t'
                  'r' -> '\r'
                  '\\' -> '\\'
                  '"' -> '"'
                  '\'' -> '\''
                  else -> esc
                }
              )
              i += 2
            } else {
              sb.append(input[i])
              i++
            }
          }
          if (i < input.length) i++
          out += Token.Str(sb.toString())
        }
        c == '(' -> {
          out += Token.LParen
          i++
        }
        c == ')' -> {
          out += Token.RParen
          i++
        }
        c == ',' -> {
          out += Token.Comma
          i++
        }
        c == '+' || c == '-' || c == '*' || c == '/' || c == '%' -> {
          out += Token.Op(c)
          i++
        }
        c.isDigit() -> {
          val start = i
          while (i < input.length && (input[i].isDigit() || input[i] == '.')) i++
          val num = input.substring(start, i).toDoubleOrNull() ?: 0.0
          out += Token.Num(num)
        }
        else -> {
          // Read multi-word identifier / property reference up to operator, paren, or comma
          val start = i
          while (
            i < input.length &&
              input[i] !in charArrayOf('+', '-', '*', '/', '%', '(', ')', ',', '"', '\'')
          ) {
            i++
          }
          val text = input.substring(start, i).trim()
          if (text.isNotEmpty()) {
            out += Token.Ident(text)
          }
        }
      }
    }
    return out
  }

  private class Parser(private val tokens: List<Token>, private val ctx: EvalContext) {
    private var pos = 0

    private fun peek(): Token? = tokens.getOrNull(pos)

    private fun next(): Token? = tokens.getOrNull(pos++)

    fun parseExpression(): Any {
      var left = parseTerm()
      while (true) {
        val op = peek() as? Token.Op ?: break
        if (op.ch != '+' && op.ch != '-') break
        next()
        val right = parseTerm()
        left =
          if (op.ch == '+') {
            val lNum = asDoubleOrNull(left)
            val rNum = asDoubleOrNull(right)
            if (lNum != null && rNum != null) lNum + rNum
            else formatValue(left) + formatValue(right)
          } else {
            (asDoubleOrNull(left) ?: 0.0) - (asDoubleOrNull(right) ?: 0.0)
          }
      }
      return left
    }

    private fun parseTerm(): Any {
      var left = parseUnary()
      while (true) {
        val op = peek() as? Token.Op ?: break
        if (op.ch != '*' && op.ch != '/' && op.ch != '%') break
        next()
        val right = parseUnary()
        val l = asDoubleOrNull(left) ?: 0.0
        val r = asDoubleOrNull(right) ?: 0.0
        left =
          when (op.ch) {
            '*' -> l * r
            '/' -> if (abs(r) < 1e-12) 0.0 else l / r
            '%' -> if (abs(r) < 1e-12) 0.0 else l % r
            else -> l
          }
      }
      return left
    }

    private fun parseUnary(): Any {
      val op = peek() as? Token.Op
      if (op != null && op.ch == '-') {
        next()
        return -(asDoubleOrNull(parseUnary()) ?: 0.0)
      }
      if (op != null && op.ch == '+') {
        next()
        return asDoubleOrNull(parseUnary()) ?: 0.0
      }
      return parsePrimary()
    }

    private fun parsePrimary(): Any {
      return when (val tok = next()) {
        is Token.Num -> tok.value
        is Token.Str -> tok.value
        is Token.LParen -> {
          val v = parseExpression()
          if (peek() is Token.RParen) next()
          v
        }
        is Token.Ident -> {
          if (peek() is Token.LParen) {
            next() // consume '('
            val args = mutableListOf<Any>()
            if (peek() !is Token.RParen) {
              while (true) {
                // Capture raw ident arg if simple table/field name, else full expression
                args += parseFunctionArg()
                if (peek() is Token.Comma) {
                  next()
                } else {
                  break
                }
              }
            }
            if (peek() is Token.RParen) next()
            callFunction(tok.text, args)
          } else {
            resolveIdentifier(tok.text)
          }
        }
        else -> ""
      }
    }

    private fun parseFunctionArg(): Any {
      // If single Ident like `Entries` or `Expenses.Amount`, pass raw name if no table match as variable
      val p = peek()
      if (p is Token.Ident) {
        val nextTok = tokens.getOrNull(pos + 1)
        if (nextTok is Token.RParen || nextTok is Token.Comma) {
          val tableMatch =
            ctx.tables.any { it.name.equals(p.text, ignoreCase = true) || it.id == p.text }
          val dotParts = p.text.split(".", limit = 2)
          val tableFieldMatch =
            dotParts.size == 2 &&
              ctx.tables.any {
                it.name.equals(dotParts[0].trim(), ignoreCase = true) || it.id == dotParts[0].trim()
              }
          if (tableMatch || tableFieldMatch) {
            next()
            return p.text
          }
        }
      }
      return parseExpression()
    }

    private fun callFunction(name: String, args: List<Any>): Any {
      return when (name.lowercase(Locale.US)) {
        "currentdate",
        "today" -> SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        "currenttime",
        "now" -> SimpleDateFormat("HH:mm", Locale.US).format(Date())
        "count" -> {
          val target = args.firstOrNull()?.toString()?.trim().orEmpty()
          val table = findTable(target)
          if (table == null) 0.0
          else ctx.records.count { it.tableId == table.id }.toDouble()
        }
        "sum" -> aggregate(args.firstOrNull()?.toString().orEmpty(), mode = "sum")
        "avg" -> aggregate(args.firstOrNull()?.toString().orEmpty(), mode = "avg")
        "min" ->
          if (args.size >= 2) {
            min(asDoubleOrNull(args[0]) ?: 0.0, asDoubleOrNull(args[1]) ?: 0.0)
          } else {
            aggregate(args.firstOrNull()?.toString().orEmpty(), mode = "min")
          }
        "max" ->
          if (args.size >= 2) {
            max(asDoubleOrNull(args[0]) ?: 0.0, asDoubleOrNull(args[1]) ?: 0.0)
          } else {
            aggregate(args.firstOrNull()?.toString().orEmpty(), mode = "max")
          }
        "and" -> args.size == 2 && args.all { truth(it) }
        "or" -> args.size == 2 && args.any { truth(it) }
        "not" -> args.size == 1 && !truth(args[0])
        "eq" -> args.size == 2 && formatValue(args[0]).equals(formatValue(args[1]),true)
        "gt" -> args.size == 2 && (asDoubleOrNull(args[0]) ?: Double.NaN) > (asDoubleOrNull(args[1]) ?: Double.NaN)
        "lt" -> args.size == 2 && (asDoubleOrNull(args[0]) ?: Double.NaN) < (asDoubleOrNull(args[1]) ?: Double.NaN)
        "distance" -> if(args.size == 4) kotlin.math.hypot((asDoubleOrNull(args[0])?:0.0)-(asDoubleOrNull(args[2])?:0.0),(asDoubleOrNull(args[1])?:0.0)-(asDoubleOrNull(args[3])?:0.0)) else 0.0
        "recordfield" -> {
          val rec=ctx.records.firstOrNull { it.id==args.getOrNull(0)?.toString() }; val field=args.getOrNull(1)?.toString()
          val key=ctx.tables.firstOrNull{it.id==rec?.tableId}?.fields?.firstOrNull{it.id==field || it.name==field}?.name ?: field
          rec?.values?.get(key).orEmpty()
        }
        "round" -> (asDoubleOrNull(args.firstOrNull()) ?: 0.0).roundToLong().toDouble()
        "floor" -> kotlin.math.floor(asDoubleOrNull(args.firstOrNull()) ?: 0.0)
        "ceil" -> kotlin.math.ceil(asDoubleOrNull(args.firstOrNull()) ?: 0.0)
        "clamp" -> {
          val v = asDoubleOrNull(args.getOrNull(0)) ?: 0.0
          val lo = asDoubleOrNull(args.getOrNull(1)) ?: 0.0
          val hi = asDoubleOrNull(args.getOrNull(2)) ?: 1.0
          v.coerceIn(min(lo, hi), max(lo, hi))
        }
        "sin" -> kotlin.math.sin(Math.toRadians(asDoubleOrNull(args.firstOrNull()) ?: 0.0))
        "cos" -> kotlin.math.cos(Math.toRadians(asDoubleOrNull(args.firstOrNull()) ?: 0.0))
        "abs" -> abs(asDoubleOrNull(args.firstOrNull()) ?: 0.0)
        "random" -> {
          val lo = (asDoubleOrNull(args.getOrNull(0)) ?: 0.0)
          val hi = (asDoubleOrNull(args.getOrNull(1)) ?: 1.0)
          if (hi <= lo) lo else lo + Random.nextDouble() * (hi - lo)
        }
        "jsonpath" -> JsonPathHelper.query(formatValue(args.getOrNull(0) ?: ""), formatValue(args.getOrNull(1) ?: ""))
        "ifexpr", "if" -> if (truth(args.getOrNull(0))) args.getOrNull(1) ?: "" else args.getOrNull(2) ?: ""
        "concat" -> args.joinToString("") { formatValue(it) }
        "len", "length" -> {
          val s = formatValue(args.firstOrNull() ?: "")
          val trimmed = s.trim()
          if (trimmed.startsWith("[") || trimmed.startsWith("{")) JsonPathHelper.count(trimmed).toDouble()
          else s.length.toDouble()
        }
        "upper" -> formatValue(args.firstOrNull() ?: "").uppercase(Locale.US)
        "lower" -> formatValue(args.firstOrNull() ?: "").lowercase(Locale.US)
        "trim" -> formatValue(args.firstOrNull() ?: "").trim()
        "contains" -> formatValue(args.getOrNull(0) ?: "").contains(formatValue(args.getOrNull(1) ?: ""), ignoreCase = true)
        "formattime" -> MediaPlaylistCodec.formatMs((asDoubleOrNull(args.firstOrNull()) ?: 0.0).toLong())
        "kv", "kvget" -> {
          val key = formatValue(args.getOrNull(0) ?: "").trim()
          val fallback = formatValue(args.getOrNull(1) ?: "")
          ctx.kvStore[key] ?: fallback
        }
        else -> ""
      }
    }

    private fun aggregate(target: String, mode: String): Double {
      val parts = target.split(".", limit = 2)
      if (parts.size != 2) return 0.0
      val table = findTable(parts[0].trim()) ?: return 0.0
      val fieldName = parts[1].trim()
      val field =
        table.fields.firstOrNull {
          it.name.equals(fieldName, ignoreCase = true) || it.id == fieldName
        }
      val key = field?.name ?: fieldName
      val nums =
        ctx.records
          .filter { it.tableId == table.id }
          .mapNotNull { rec ->
            (rec.values[key] ?: rec.values.entries.firstOrNull { it.key.equals(key, true) }?.value)
              ?.toDoubleOrNull()
          }
      if (nums.isEmpty()) return 0.0
      return when (mode) {
        "sum" -> nums.sum()
        "avg" -> nums.average()
        "min" -> nums.min()
        "max" -> nums.max()
        else -> 0.0
      }
    }

    private fun findTable(nameOrId: String): DataTypeSchema? =
      ctx.tables.firstOrNull {
        it.name.equals(nameOrId, ignoreCase = true) || it.id == nameOrId
      }

    private fun resolveIdentifier(ident: String): Any {
      val lower = ident.lowercase(Locale.US)
      if (lower == "current date" || lower == "currentdate" || lower == "today") {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
      }
      if (lower == "current time" || lower == "currenttime" || lower == "now") {
        return SimpleDateFormat("HH:mm", Locale.US).format(Date())
      }
      if (lower == "true") return "true"
      if (lower == "false") return "false"

      // Variable lookup
      ctx.variables.entries.firstOrNull { it.key.equals(ident, ignoreCase = true) }?.let {
        return it.value.toDoubleOrNull() ?: it.value
      }

      // Object.Property lookup
      val dotIdx = ident.lastIndexOf('.')
      if (dotIdx > 0) {
        val objRef = ident.substring(0, dotIdx).trim()
        val propRef = ident.substring(dotIdx + 1).trim()
        val obj =
          ctx.objects.firstOrNull {
            it.name.equals(objRef, ignoreCase = true) || it.id == objRef
          }
        if (obj != null) {
          val prop =
            obj.properties.entries
              .firstOrNull { it.key.equals(propRef, ignoreCase = true) }
              ?.value
          return when (prop) {
            is PropertyValue.NumberVal -> prop.value
            is PropertyValue.BoolVal -> prop.value.toString()
            is PropertyValue.TextVal -> prop.value
            is PropertyValue.ColorVal -> prop.hexName
            null ->
              when (propRef.lowercase(Locale.US)) {
                "x" -> obj.x.toDouble()
                "y" -> obj.y.toDouble()
                "width" -> obj.widthFraction.toDouble()
                "height" -> obj.heightDp.toDouble()
                "rotation" -> obj.rotationDegrees.toDouble()
                else -> ""
              }
          }
        }
      }

      // Bare object name -> default value/text property
      val obj = ctx.objects.firstOrNull { it.name.equals(ident, ignoreCase = true) || it.id == ident }
      if (obj != null) {
        val prop =
          obj.properties["value"] ?: obj.properties["text"] ?: obj.properties.values.firstOrNull()
        return when (prop) {
          is PropertyValue.NumberVal -> prop.value
          is PropertyValue.TextVal -> prop.value
          is PropertyValue.BoolVal -> prop.value.toString()
          else -> ""
        }
      }

      return ident
    }

    private fun truth(value: Any?): Boolean = value == true || value.toString().equals("true",true) || value.toString().toDoubleOrNull()==1.0

    private fun asDoubleOrNull(value: Any?): Double? =
      when (value) {
        is Double -> value
        is Int -> value.toDouble()
        is String -> value.trim().toDoubleOrNull()
        else -> null
      }
  }
}
