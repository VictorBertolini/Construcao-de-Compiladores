package com.compiladores.codegen;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Variante textual da TAM. A máquina só recebe o assembly, sem acesso à AST. */
public final class TamMachine {
    private final List<String[]> code = new ArrayList<>();
    private final Map<String, Integer> labels = new HashMap<>();
    private final List<Object> stack = new ArrayList<>();
    private int pc, lb;

    private TamMachine(String assembly) {
        for (String line : assembly.lines().toList()) {
            line = line.strip();
            if (line.isEmpty()) continue;
            if (line.endsWith(":")) {
                String name = line.substring(0, line.length() - 1);
                if (labels.put(name, code.size()) != null)
                    throw new IllegalArgumentException("rótulo duplicado: " + name);
            } else {
                // O terceiro campo pode ser uma string com espaços.
                code.add(line.split("\\s+", 3));
            }
        }
    }

    public static void execute(String assembly, BufferedReader input, PrintStream output) throws IOException {
        new TamMachine(assembly).run(input, output);
    }

    private int target(String name) {
        Integer address = labels.get(name);
        if (address == null) throw new IllegalArgumentException("rótulo desconhecido: " + name);
        return address;
    }
    private int address(String[] i) {
        int base = switch (i[1]) {
            case "LB" -> lb;
            case "SB" -> 0;
            default -> throw new IllegalArgumentException("base inválida: " + i[1]);
        };
        return base + Integer.parseInt(i[2]);
    }
    private Object pop() { return stack.remove(stack.size() - 1); }
    private void drop(int count) { stack.subList(stack.size() - count, stack.size()).clear(); }

    private void call(String label) {
        int base = stack.size();
        stack.add(0);   // elo estático: todas as rotinas são globais
        stack.add(lb);  // elo dinâmico: base de quem chamou
        stack.add(pc);  // próxima instrução do chamador
        lb = base;
        pc = target(label);
    }
    private void restore(boolean hasResult, int arguments) {
        Object result = hasResult ? pop() : null;
        pc = (int) stack.get(lb + 2);
        int caller = (int) stack.get(lb + 1);
        drop(stack.size() - lb + arguments);
        lb = caller;
        if (hasResult) stack.add(result);
    }

    private void run(BufferedReader input, PrintStream output) throws IOException {
        while (true) {
            int current = pc;
            try {
                String[] i = code.get(pc++);
                switch (i[0]) {
                    case "HALT" -> { return; }
                    case "PUSH" -> stack.add(initial(i[1]));
                    case "POP" -> drop(Integer.parseInt(i[1]));
                    case "LOADL" -> stack.add(literal(i[1], i[2]));
                    case "LOAD" -> stack.add(stack.get(address(i)));
                    case "STORE" -> stack.set(address(i), pop());
                    case "CALL" -> call(i[1]);
                    case "RETURN" -> restore(i[1].equals("1"), Integer.parseInt(i[2]));
                    case "JUMP" -> pc = target(i[1]);
                    case "JUMPIF_FALSE" -> { if (!(boolean) pop()) pc = target(i[1]); }
                    case "JUMPIF_TRUE" -> { if ((boolean) pop()) pc = target(i[1]); }
                    case "CONV" -> stack.add(convert((Number) pop(), i[1]));
                    case "NOT" -> stack.add(!(boolean) pop());
                    case "NEG" -> stack.add(negate((Number) pop()));
                    case "BINARY" -> {
                        Object right = pop(), left = pop();
                        stack.add(binary(i[1], left, right));
                    }
                    case "PRINT" -> output.println(pop());
                    case "READ" -> {
                        String line = input.readLine();
                        if (line == null) throw new IllegalArgumentException("read() encontrou fim da entrada");
                        stack.add(line);
                    }
                    default -> throw new IllegalArgumentException("operação desconhecida: " + i[0]);
                }
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("instrução " + current + ": " + e.getMessage(), e);
            }
        }
    }

    private static Object initial(String type) {
        return switch (type) {
            case "int" -> 0;
            case "long" -> 0L;
            case "float" -> 0f;
            case "double" -> 0d;
            case "string" -> "";
            case "boolean" -> false;
            default -> throw new IllegalArgumentException("tipo inválido: " + type);
        };
    }
    private static Object literal(String type, String text) {
        return switch (type) {
            case "int" -> Integer.parseInt(text);
            case "float" -> Float.parseFloat(text);
            case "boolean" -> Boolean.parseBoolean(text);
            case "string" -> text.substring(1, text.length() - 1).translateEscapes();
            default -> throw new IllegalArgumentException("literal inválido: " + type);
        };
    }
    private static Number convert(Number n, String type) {
        return switch (type) {
            case "long" -> n.longValue();
            case "float" -> n.floatValue();
            case "double" -> n.doubleValue();
            default -> throw new IllegalArgumentException("conversão inválida para " + type);
        };
    }
    private static Number negate(Number n) {
        if (n instanceof Integer) return -n.intValue();
        if (n instanceof Long) return -n.longValue();
        if (n instanceof Float) return -n.floatValue();
        return -n.doubleValue();
    }

    // CONV já promoveu os dois operandos para o mesmo tipo.
    private static Object binary(String op, Object left, Object right) {
        if (left instanceof String || left instanceof Boolean)
            return op.equals("equal") ? left.equals(right) : left.toString() + right;
        Number a = (Number) left, b = (Number) right;
        if (a instanceof Integer || a instanceof Long) {
            long x = a.longValue(), y = b.longValue();
            if (op.equals("equal")) return x == y;
            if (op.equals("<")) return x < y;
            if (op.equals(">")) return x > y;
            if (op.equals("<=")) return x <= y;
            if (op.equals(">=")) return x >= y;
            if (y == 0 && (op.equals("/") || op.equals("%")))
                throw new ArithmeticException("divisão inteira por zero");
            long result = switch (op) {
                case "+" -> x + y;
                case "-" -> x - y;
                case "*" -> x * y;
                case "/" -> x / y;
                case "%" -> x % y;
                default -> throw new IllegalArgumentException("operador inválido: " + op);
            };
            if (a instanceof Integer) return (int) result;
            return result;
        }
        double x = a.doubleValue(), y = b.doubleValue();
        return switch (op) {
            case "equal" -> x == y;
            case "<" -> x < y;
            case ">" -> x > y;
            case "<=" -> x <= y;
            case ">=" -> x >= y;
            case "+" -> a instanceof Float ? (Number) (a.floatValue() + b.floatValue()) : x + y;
            case "-" -> a instanceof Float ? (Number) (a.floatValue() - b.floatValue()) : x - y;
            case "*" -> a instanceof Float ? (Number) (a.floatValue() * b.floatValue()) : x * y;
            case "/" -> a instanceof Float ? (Number) (a.floatValue() / b.floatValue()) : x / y;
            default -> throw new IllegalArgumentException("operador inválido: " + op);
        };
    }
}
