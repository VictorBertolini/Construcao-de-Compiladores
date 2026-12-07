package com.compiladores.codegen;

import com.compiladores.ast.Ast.*;
import com.compiladores.ast.Visitor;
import com.compiladores.symbols.Symbol;
import com.compiladores.types.Tipo;
import com.compiladores.types.TypeRules;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static com.compiladores.types.Tipo.*;

/** Emite assembly de pilha a partir da árvore identificada e tipada. */
public final class CodeGenerator implements Visitor<Void> {
    private final StringBuilder code = new StringBuilder();
    private final Map<CallExpr, Symbol> calls;
    // A chave é a declaração do CP4, pois dois blocos podem usar o mesmo nome.
    private final Map<Node, String> addresses = new IdentityHashMap<>();
    private int labels, nextSlot, arity;
    private Tipo returnType; // null durante a inicialização das globais

    private CodeGenerator(Map<CallExpr, Symbol> calls) { this.calls = calls; }

    public static String generate(Program program, Map<CallExpr, Symbol> calls) {
        CodeGenerator generator = new CodeGenerator(calls);
        program.accept(generator);
        return generator.code.toString();
    }

    private void emit(String instruction) { code.append("    ").append(instruction).append('\n'); }
    private String label() { return "L" + labels++; }
    private void mark(String name) { code.append(name).append(":\n"); }

    @Override public Void visitProgram(Program n) {
        Tipo entry = null;
        for (Item item : n.items) {
            if (item instanceof VarDecl v) v.accept(this);
            if (item instanceof FunctionDecl f && f.name.equals("main") && f.params.isEmpty())
                entry = Tipo.fromName(f.returnType.name);
            if (item instanceof ProcedureDecl p && p.name.equals("main") && p.params.isEmpty())
                entry = VOID;
        }
        if (entry == null || (entry != VOID && entry != INT))
            throw new IllegalArgumentException("esperada 'function void main()' ou 'function int main()'");
        emit("CALL fn_main");
        if (entry == INT) emit("POP 1");
        emit("HALT");
        for (Item item : n.items) if (!(item instanceof VarDecl)) item.accept(this);
        return null;
    }

    private void routine(String name, List<Param> params, Block body, Tipo type) {
        mark("fn_" + name);
        returnType = type;
        arity = params.size();
        nextSlot = -arity;
        for (Param p : params) p.accept(this);
        nextSlot = 3; // LB[0..2] contém elo estático, elo dinâmico e endereço de retorno
        for (Node stmt : body.statements) stmt.accept(this);
        if (type == VOID) emit("RETURN 0 " + arity);
    }

    @Override public Void visitFunctionDecl(FunctionDecl n) {
        routine(n.name, n.params, n.body, Tipo.fromName(n.returnType.name));
        return null;
    }
    @Override public Void visitProcedureDecl(ProcedureDecl n) {
        routine(n.name, n.params, n.body, VOID);
        return null;
    }
    @Override public Void visitType(Type n) { return null; }
    @Override public Void visitParam(Param n) {
        addresses.put(n, "LB " + nextSlot++);
        return null;
    }

    private void value(Expr e, Tipo target) {
        e.accept(this);
        if (target != ANY && e.inferredType != target) emit("CONV " + target);
    }

    @Override public Void visitVarDecl(VarDecl n) {
        Tipo type = Tipo.fromName(n.type.name);
        String address = (returnType == null ? "SB " : "LB ") + nextSlot++;
        addresses.put(n, address);
        emit("PUSH " + type);
        if (n.initial != null) {
            value(n.initial, type);
            emit("STORE " + address);
        }
        return null;
    }

    private void release(int first) {
        if (nextSlot > first) emit("POP " + (nextSlot - first));
        nextSlot = first;
    }

    @Override public Void visitBlock(Block n) {
        int first = nextSlot;
        for (Node stmt : n.statements) stmt.accept(this);
        release(first);
        return null;
    }
    @Override public Void visitAssign(Assign n) {
        value(n.value, n.target.decl.tipo);
        emit("STORE " + addresses.get(n.target.decl.declaration));
        return null;
    }
    @Override public Void visitId(Id n) {
        emit("LOAD " + addresses.get(n.decl.declaration));
        return null;
    }
    @Override public Void visitCallExpr(CallExpr n) {
        Symbol routine = calls.get(n);
        for (int i = 0; i < n.args.size(); i++) value(n.args.get(i), routine.paramTypes.get(i));
        switch (n.name) {
            case "print" -> emit("PRINT");
            case "read" -> emit("READ");
            default -> emit("CALL fn_" + n.name);
        }
        return null;
    }
    @Override public Void visitCallStmt(CallStmt n) {
        n.call.accept(this);
        if (n.call.inferredType != VOID) emit("POP 1");
        return null;
    }
    @Override public Void visitReturn(Return n) {
        if (n.value != null) value(n.value, returnType);
        emit("RETURN " + (n.value == null ? 0 : 1) + " " + arity);
        return null;
    }

    @Override public Void visitIf(If n) {
        String end = label();
        for (Branch branch : n.branches) {
            String next = label();
            branch.condition.accept(this);
            emit("JUMPIF_FALSE " + next);
            branch.accept(this);
            emit("JUMP " + end);
            mark(next);
        }
        if (n.elseBody != null) n.elseBody.accept(this);
        mark(end);
        return null;
    }
    @Override public Void visitBranch(Branch n) { return n.body.accept(this); }

    private void loop(Expr condition, Block body, Assign step) {
        String start = label(), end = label();
        mark(start);
        if (condition != null) {
            condition.accept(this);
            emit("JUMPIF_FALSE " + end);
        }
        body.accept(this);
        if (step != null) step.accept(this);
        emit("JUMP " + start);
        mark(end);
    }
    @Override public Void visitWhile(While n) {
        loop(n.condition, n.body, null);
        return null;
    }
    @Override public Void visitFor(For n) {
        int first = nextSlot;
        if (n.init != null) n.init.accept(this);
        loop(n.condition, n.body, n.step);
        release(first);
        return null;
    }

    @Override public Void visitIntLiteral(IntLiteral n) {
        try { emit("LOADL int " + Integer.parseInt(n.value)); }
        catch (NumberFormatException ex) {
            throw new IllegalArgumentException("linha " + n.line + ": literal fora do intervalo de int");
        }
        return null;
    }
    @Override public Void visitRealLiteral(RealLiteral n) {
        if (!Float.isFinite(Float.parseFloat(n.value)))
            throw new IllegalArgumentException("linha " + n.line + ": literal fora do intervalo de float");
        emit("LOADL float " + n.value);
        return null;
    }
    @Override public Void visitBoolLiteral(BoolLiteral n) { emit("LOADL boolean " + n.value); return null; }
    @Override public Void visitStringLiteral(StringLiteral n) {
        emit("LOADL string " + n.value.replace("\r", "\\r"));
        return null;
    }
    @Override public Void visitCharLiteral(CharLiteral n) {
        throw new IllegalArgumentException("linha " + n.line + ": char não suportado");
    }
    @Override public Void visitUnary(Unary n) {
        n.operand.accept(this);
        if (n.op.equals("-")) emit("NEG");
        if (n.op.equals("not")) emit("NOT");
        return null;
    }
    @Override public Void visitBin(Bin n) {
        if (n.op.equals("and") || n.op.equals("or")) {
            // Curto-circuito: o caminho que pula o operando direito repõe o resultado.
            boolean or = n.op.equals("or");
            String skip = label(), end = label();
            n.left.accept(this);
            emit((or ? "JUMPIF_TRUE " : "JUMPIF_FALSE ") + skip);
            n.right.accept(this);
            emit("JUMP " + end);
            mark(skip);
            emit("LOADL boolean " + or);
            mark(end);
        } else {
            Tipo left = n.left.inferredType, right = n.right.inferredType;
            Tipo common = TypeRules.assignable(left, right) ? left : right;
            value(n.left, common);
            value(n.right, common);
            emit("BINARY " + n.op);
        }
        return null;
    }
}
