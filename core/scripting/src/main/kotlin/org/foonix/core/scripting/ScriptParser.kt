package org.foonix.core.scripting

class ScriptParser {
    fun parse(input: String): ScriptDocument {
        val state = ParseState(input)
        val nodes = state.parseSequence(stopChars = emptySet())
        return ScriptDocument(source = input, nodes = nodes)
    }

    private class ParseState(private val input: String) {
        var pos: Int = 0

        fun eof(): Boolean = pos >= input.length
        fun peek(): Char = input[pos]

        fun parseSequence(stopChars: Set<Char>): List<ScriptNode> {
            val nodes = mutableListOf<ScriptNode>()
            val literal = StringBuilder()

            fun flushLiteral() {
                if (literal.isNotEmpty()) {
                    nodes.add(ScriptNode.Literal(literal.toString()))
                    literal.setLength(0)
                }
            }

            while (!eof()) {
                val ch = peek()
                if (ch in stopChars) break

                when (ch) {
                    '\'' -> {
                        pos++
                        if (!eof() && peek() == '\'') {
                            literal.append('\'')
                            pos++
                        } else {
                            while (!eof()) {
                                val qc = input[pos++]
                                if (qc == '\'') {
                                    if (!eof() && peek() == '\'') {
                                        literal.append('\'')
                                        pos++
                                    } else {
                                        break
                                    }
                                } else {
                                    literal.append(qc)
                                }
                            }
                        }
                    }

                    '%' -> {
                        val end = input.indexOf('%', pos + 1)
                        if (end == pos + 1) {
                            literal.append('%')
                            pos += 2
                        } else if (end > pos + 1 && isValidVarName(input.substring(pos + 1, end))) {
                            flushLiteral()
                            nodes.add(ScriptNode.Variable(input.substring(pos + 1, end)))
                            pos = end + 1
                        } else {
                            literal.append('%')
                            pos++
                        }
                    }

                    '$' -> {
                        if (pos + 1 < input.length && input[pos + 1] == '$') {
                            literal.append('$')
                            pos += 2
                        } else {
                            val parsed = tryParseFunction()
                            if (parsed != null) {
                                flushLiteral()
                                nodes.add(parsed)
                            } else {
                                literal.append('$')
                                pos++
                            }
                        }
                    }

                    '[' -> {
                        val closeIdx = findMatching(pos, '[', ']')
                        if (closeIdx >= 0) {
                            flushLiteral()
                            pos++
                            val inner = parseSequence(setOf(']'))
                            if (!eof() && peek() == ']') pos++
                            nodes.add(ScriptNode.Conditional(inner))
                        } else {
                            literal.append('[')
                            pos++
                        }
                    }

                    '<' -> {
                        val closeIdx = findMatching(pos, '<', '>')
                        if (closeIdx >= 0) {
                            flushLiteral()
                            pos++
                            val inner = parseSequence(setOf('>'))
                            if (!eof() && peek() == '>') pos++
                            nodes.add(ScriptNode.Dimmed(inner))
                        } else {
                            literal.append('<')
                            pos++
                        }
                    }

                    else -> {
                        literal.append(ch)
                        pos++
                    }
                }
            }

            flushLiteral()
            return nodes
        }

        private fun tryParseFunction(): ScriptNode.FunctionCall? {
            val start = pos
            var i = pos + 1
            while (i < input.length && (input[i].isLetterOrDigit() || input[i] == '_')) {
                i++
            }
            if (i == pos + 1 || i >= input.length || input[i] != '(') {
                pos = start
                return null
            }
            val fnName = input.substring(pos + 1, i).lowercase()
            pos = i + 1 // skip '('

            val args = mutableListOf<List<ScriptNode>>()
            while (true) {
                if (eof()) {
                    break
                }
                if (peek() == ')') {
                    pos++
                    break
                }
                val argNodes = parseSequence(setOf(',', ')'))
                args.add(argNodes)
                if (eof()) break
                val delim = peek()
                pos++
                if (delim == ')') break
                if (delim == ',' && !eof() && peek() == ')') {
                    args.add(emptyList())
                    pos++
                    break
                }
            }
            return ScriptNode.FunctionCall(fnName, args)
        }

        private fun isValidVarName(name: String): Boolean {
            if (name.isEmpty()) return false
            return name.all { it.isLetterOrDigit() || it == '_' || it == ' ' || it == '-' }
        }

        private fun findMatching(start: Int, open: Char, close: Char): Int {
            var depth = 0
            var i = start
            var inQuote = false
            while (i < input.length) {
                val c = input[i]
                if (c == '\'') {
                    if (inQuote && i + 1 < input.length && input[i + 1] == '\'') {
                        i += 2
                        continue
                    }
                    inQuote = !inQuote
                } else if (!inQuote) {
                    if (c == open) depth++
                    else if (c == close) {
                        depth--
                        if (depth == 0) return i
                    }
                }
                i++
            }
            return -1
        }
    }
}
