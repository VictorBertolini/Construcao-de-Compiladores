package com.compiladores;

import com.compiladores.codegen.CodeGenerator;
import com.compiladores.entity.Parser;
import com.compiladores.entity.Scanner;
import com.compiladores.visitor.SemanticAnalyzer;
import java.util.List;

/** Uma única leitura dos tokens. Cada fase só recebe uma entrada válida. */
public final class Compiler {
    private Compiler() { }

    public record Result(String stage, List<String> errors, List<String> warnings, String assembly) {
        public boolean success() { return assembly != null; }
    }

    public static Result compile(String source) {
        Scanner scanner = new Scanner(source);
        Parser parser = new Parser(scanner);
        if (!scanner.getErrors().isEmpty())
            return new Result("léxico", List.copyOf(scanner.getErrors()), List.of(), null);
        Parser.ParseResult parsed = parser.parse();
        if (!parsed.accepted()) return new Result("sintático", parsed.errors, List.of(), null);
        SemanticAnalyzer semantic = new SemanticAnalyzer();
        semantic.analyze(parsed.ast);
        if (!semantic.canGenerateCode())
            return new Result("semântico", semantic.getErrors(), semantic.getWarnings(), null);
        try {
            String assembly = CodeGenerator.generate(parsed.ast, semantic.getCallDeclarations());
            return new Result("sucesso", List.of(), semantic.getWarnings(), assembly);
        } catch (IllegalArgumentException e) {
            return new Result("de geração", List.of(e.getMessage()), semantic.getWarnings(), null);
        }
    }
}
