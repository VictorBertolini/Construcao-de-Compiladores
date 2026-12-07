import com.compiladores.Compiler;
import com.compiladores.codegen.TamMachine;
import java.io.*;
import java.nio.file.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Testes de ponta a ponta. A execução só recebe a saída textual do gerador. */
public class FinalSmokeTest {
    private static int checks;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }

    private static String sample(String name) throws IOException {
        return Files.readString(Path.of("code", "apresentacao", name + ".txt"));
    }

    private static void reject(String source, String stage, String detail) {
        Compiler.Result r = Compiler.compile(source);
        check(r.assembly() == null && stage.equals(r.stage()) && r.errors().toString().contains(detail),
                "Esperado erro " + stage + " com " + detail + ". Obtido " + r);
    }

    private static void run(String source, String input, String expected) throws IOException {
        Compiler.Result result = Compiler.compile(source);
        check(result.success(), result.errors().toString());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        TamMachine.execute(result.assembly(), new BufferedReader(new StringReader(input)),
                new PrintStream(bytes, true, UTF_8));
        String output = bytes.toString(UTF_8).replace("\r\n", "\n");
        check(expected.equals(output), "Esperado [" + expected + "], obtido [" + output + "]");
    }

    public static void main(String[] args) throws IOException {
        checks = 0;
        reject(sample("01_lexico"), "léxico", "@");
        reject(sample("02_sintatico"), "sintático", "esperado ';'");
        reject(sample("03_semantico"), "semântico", "esperado int, veio string");
        run(sample("04_variaveis"), "", "24\n");
        run(sample("05_funcao"), "", "13\n");
        reject("function void main(){ print(x); }", "semântico", "não declarado");
        reject("int x;", "de geração", "main()");
        reject("function void main(int x){}", "de geração", "main()");
        reject("function void main(){ print(999999999999); }", "de geração", "intervalo");
        run(Files.readString(Path.of("test/programas/recursiva.txt"))
                + "\nfunction int main(){ print(fat(6)); return 0; }", "", "720\n");
        run(Files.readString(Path.of("test/programas/tipos_valido_completo.txt"))
                + "\nfunction void main(){ print(principal()); }", " abc\n", "teste abc\n10\n");
        run("""
                int x = 4;
                function int inc(int n) { n = n + 1; return n; }
                int y = inc(x);
                function void muda() { x = 8; return; }
                function void main() {
                    { int x = 3; muda(); print(x); }
                    print(x); print(y); inc(10); print(inc(inc(y)));
                }
                """, "", "3\n8\n5\n7\n");
        run("""
                function void main() {
                    int s = 0;
                    for (int i = 0; i < 5; i = i + 1) {
                        int j = i;
                        while (j > 0) { int x = j; s = s + x; j = j - 1; }
                    }
                    int i = s;
                    if (i < 20) { print(1); } elif (i equal 20) { print(i); } else { print(0); }
                }
                """, "", "20\n");
        run("""
                function boolean falha() { print(1 / 0); return false; }
                function void main() {
                    print(false and falha()); print(true or falha()); print(not false and true);
                    print(7 / 2); print(-7 % 2); print(+5 * (2 + 3));
                }
                """, "", "false\ntrue\ntrue\n3\n-1\n25\n");
        run("""
                function double metade(double x) { return x / 2; }
                function long maior(long x) { return x + 2; }
                function void main() {
                    print(maior(2147483647)); print(metade(7)); print(1.5 + 2);
                    print(0.1 + 0.2); print(1 equal 1.0); print(-0.0 equal 0.0);
                    print("a b" equal ("a" + " b")); print("olá \\"x\\"\\t" + read());
                }
                """, "a b\n", "2147483649\n3.5\n3.5\n0.3\ntrue\ntrue\ntrue\nolá \"x\"\ta b\n");
        String warning = "function void main(){ int x; print(x); }";
        check(Compiler.compile(warning).warnings().size() == 1, "aviso ausente");
        run(warning, "", "0\n");
        run("""
                function void main() {
                    int i = 0;
                    for (;;) { if (i >= 3) { print(i); return; } i = i + 1; }
                }
                """, "", "3\n");
        System.out.println("OK: " + checks + " verificações da entrega final.");
    }
}
