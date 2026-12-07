package com.compiladores;

import com.compiladores.codegen.TamMachine;
import com.compiladores.entity.Parser;
import com.compiladores.entity.Scanner;
import com.compiladores.entity.Token;
import com.compiladores.visitor.IdentificationVisitor;
import com.compiladores.visitor.SemanticAnalyzer;
import com.compiladores.visitor.SourcePrinter;
import com.compiladores.visitor.TreePrinter;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Main {
    public static void main(String[] args) {
        try {
            int status = run(args);
            if (status != 0) System.exit(status);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Erro: " + e.getMessage());
            System.exit(1);
        }
    }

    private static int run(String[] args) throws IOException {
        String mode = args.length > 0 && args[0].startsWith("--") ? args[0] : "";
        if (!(mode.isEmpty() && args.length <= 1
                || mode.equals("--gerar") && args.length == 3
                || (mode.equals("--executar") || mode.equals("--codigo") || mode.equals("--analise")) && args.length == 2)) {
            System.err.println("Uso: [fonte.txt] | --analise fonte.txt | --codigo fonte.txt | --gerar fonte.txt saida.tam | --executar saida.tam");
            return mode.equals("--ajuda") ? 0 : 2;
        }
        Path file = Path.of(args.length == 0 ? "code/main.txt" : args[mode.isEmpty() ? 0 : 1]);
        String source = Files.readString(file);
        if (mode.equals("--analise")) return analyze(source);
        String assembly;
        if (mode.equals("--executar")) {
            assembly = source;
        } else {
            Compiler.Result result = Compiler.compile(source);
            result.warnings().forEach(System.err::println);
            if (!result.success()) {
                System.err.println("Erro " + result.stage() + ". Geração interrompida.");
                result.errors().forEach(System.err::println);
                return 1;
            }
            assembly = result.assembly();
            if (mode.equals("--codigo")) {
                System.out.print(assembly);
                return 0;
            }
            if (mode.equals("--gerar")) {
                Path destination = Path.of(args[2]);
                if (Files.exists(destination) && Files.isSameFile(file, destination))
                    throw new IllegalArgumentException("a saída deve ser diferente do fonte");
                Files.writeString(destination, assembly);
                System.out.println("Código gerado em " + destination);
                return 0;
            }
        }
        TamMachine.execute(assembly, new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)), System.out);
        return 0;
    }

    // Permite examinar os exemplos dos checkpoints, inclusive os que não têm main.
    private static int analyze(String source) {
        Scanner scanner = new Scanner(source);
        System.out.println("Tokens reconhecidos:");
        for (Token token; (token = scanner.nextToken()) != null;) System.out.println(token);
        Parser.ParseResult parsed = new Parser(source).parse();
        if (!parsed.accepted()) {
            parsed.errors.forEach(System.err::println);
            return 1;
        }
        System.out.println("AST:\n" + new TreePrinter().print(parsed.ast));
        System.out.println("Código reimpresso:\n" + new SourcePrinter().print(parsed.ast));
        IdentificationVisitor ids = new IdentificationVisitor();
        ids.analyze(parsed.ast);
        System.out.println(ids.report());
        SemanticAnalyzer semantic = new SemanticAnalyzer();
        semantic.analyze(parsed.ast);
        System.out.print(semantic.report());
        return semantic.canGenerateCode() ? 0 : 1;
    }
}
