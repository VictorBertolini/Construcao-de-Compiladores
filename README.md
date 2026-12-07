# Entrega final — Compilador e gerador de código

**Grupo** — Sthephanny Caroline e Victor Bertolini

O compilador lê o fonte, verifica a sintaxe e os tipos, gera instruções de pilha e executa o programa. A máquina virtual recebe somente o texto gerado. O JAR em `dist/` já está compilado para Java 17 ou superior.

## Apresentação

Na pasta que contém este README, execute no Linux ou no Git Bash:

```bash
bash apresentar.sh --pausar
```

Pressione Enter para avançar entre os exemplos. Para rodar tudo de uma vez, use `bash apresentar.sh`. O script procura o Java no PATH, em JAVA_HOME e no runtime local do JetBrains Toolbox para Linux. O Maven só é necessário para a opção de testes via Maven.

| Arquivo em `code/apresentacao/` | O que mostrar | Resultado esperado |
|---|---|---|
| `01_lexico.txt` | O scanner encontra um caractere fora do alfabeto | `@` na linha 2, coluna 20 |
| `02_sintatico.txt` | Falta o ponto e vírgula depois de `print("Olá")` | O parser encontra `}` na linha 3 quando esperava `;` |
| `03_semantico.txt` | A declaração é válida pela gramática, mas o valor é incompatível | Linha 2, `idade` espera `int` e recebe `string` |
| `04_variaveis.txt` | A global `preco` vale 8. O `main` declara `quantidade` e `total` | Imprime `24` |
| `05_funcao.txt` | O `main` chama `soma(10, 3)`, guarda o retorno e o imprime | Imprime `13` |

Os erros ficam em arquivos separados porque a análise semântica exige uma árvore válida. Nos três primeiros exemplos, a compilação termina com status 1 e não produz instruções. O script prossegue para o próximo exemplo. Nos dois últimos, ele salva o código em um arquivo temporário, exibe as instruções e executa esse arquivo em outro processo.

## Execução individual dos programas-teste

Execute os comandos abaixo na raiz do projeto, com Java 17 ou superior.

| Programa | Comando | Resultado esperado |
|---|---|---|
| Erro léxico | `java -jar dist/compilador.jar code/apresentacao/01_lexico.txt` | Caractere inválido `@` |
| Erro sintático | `java -jar dist/compilador.jar code/apresentacao/02_sintatico.txt` | Ausência de `;` |
| Erro semântico | `java -jar dist/compilador.jar code/apresentacao/03_semantico.txt` | Incompatibilidade entre `int` e `string` |
| Declaração de variáveis e main | `java -jar dist/compilador.jar code/apresentacao/04_variaveis.txt` | `24` |
| Função simples e main | `java -jar dist/compilador.jar code/apresentacao/05_funcao.txt` | `13` |

## Opções de execução

| Opção | Comando | Finalidade |
|---|---|---|
| `--analise` | `java -jar dist/compilador.jar --analise code/apresentacao/05_funcao.txt` | Exibe tokens, AST, resoluções de identificadores e análise semântica |
| `--codigo` | `java -jar dist/compilador.jar --codigo code/apresentacao/05_funcao.txt` | Exibe o código TAM gerado |
| `--gerar` | `java -jar dist/compilador.jar --gerar code/apresentacao/05_funcao.txt soma.tam` | Salva o código gerado em um arquivo `.tam` |
| `--executar` | `java -jar dist/compilador.jar --executar soma.tam` | Executa o arquivo `.tam` previamente gerado |
| Apresentação completa | `bash apresentar.sh --pausar` | Executa os cinco programas com pausas entre eles |

> Caso sejam encontrados erros léxicos, sintáticos ou semânticos, a geração de código é interrompida. Avisos não impedem a execução.

### Como explicar a chamada de função

No último programa, acompanhe estas instruções na tela.

1. A execução começa com `CALL fn_main`. A instrução seguinte é `HALT`, para encerrar quando o principal retornar.
2. Dentro do principal, `PUSH int` reserva a variável `resultado`. Os dois `LOADL` empilham 10 e 3, nessa ordem.
3. `CALL fn_soma` cria o registro de ativação. A função lê os argumentos em `LB -2` e `LB -1`. O operador `BINARY +` soma os dois valores.
4. `RETURN 1 2` preserva um resultado e retira os dois argumentos junto com o registro da chamada. O valor 13 fica no topo da pilha de quem chamou.
5. `STORE LB 3` grava 13 em `resultado`. O `LOAD` recupera o valor e `PRINT` o imprime.

## Rodar um arquivo por vez

Com Java 17+ no PATH, estes comandos funcionam no Linux e no Windows.

```bash
java -jar dist/compilador.jar
java -jar dist/compilador.jar code/apresentacao/04_variaveis.txt
java -jar dist/compilador.jar --codigo code/apresentacao/05_funcao.txt
java -jar dist/compilador.jar --gerar code/apresentacao/05_funcao.txt soma.tam
java -jar dist/compilador.jar --executar soma.tam
java -jar dist/compilador.jar --analise code/exemplo_cp5.txt
```

Sem argumentos, o compilador executa `code/main.txt`. A opção `--codigo` mostra as instruções sem executá-las. A opção `--gerar` grava o arquivo apenas se a compilação passar. Se o arquivo já existir e a compilação falhar, a versão antiga permanece. Use `--analise` para examinar tokens, árvore, código reimpresso, vínculos e tipos, inclusive nos exemplos antigos sem `main`.

## Organização

| Arquivo ou pasta em `src/main/java/com/compiladores/` | Responsabilidade |
|---|---|
| `Main.java` | Leitura de arquivos, opções do terminal e diagnósticos |
| `Compiler.java` | Coordenação das fases e interrupção em caso de erro |
| `entity/` e `ast/` | Scanner, parser LL(1) e árvore de sintaxe abstrata |
| `visitor/SemanticAnalyzer.java` | Identificação, tipos e vínculos das chamadas |
| `codegen/CodeGenerator.java` | Percurso da árvore tipada, endereços, rótulos e instruções |
| `codegen/TamMachine.java` | Resolução de rótulos e execução do código gerado |

O [README do CP5](README-CP5.md) registra as regras de tipos. A gramática continua em [gramatica-first-follow.md](gramatica-first-follow.md). O modo de execução exige uma rotina global `function void main()` ou `function int main()`. O retorno inteiro do principal é descartado. Para exibir um valor, use `print`.

## Geração e execução

A máquina segue o modelo de pilha da TAM proposto no CP5. O formato `.tam` é uma variante textual do grupo, com instruções próprias para conversão, operações e entrada e saída. Use o executor incluído. Não foi verificada compatibilidade com montadores externos.

Cada valor ocupa uma posição da pilha. A implementação usa valores Java, inclusive referências a strings. As globais são inicializadas na ordem do fonte antes de chamar o principal. A base global `SB` vale zero. A base local `LB` muda a cada chamada.

| Deslocamento relativo a LB | Conteúdo |
|---|---|
| `-n` até `-1` | Parâmetros por valor, da esquerda para a direita |
| `0` | Elo estático, sempre global pela gramática do projeto |
| `1` | Elo dinâmico, base do chamador |
| `2` | Endereço da próxima instrução do chamador |
| `3` em diante | Variáveis locais e temporários |

O gerador usa a declaração resolvida pelo CP4 como chave de endereço. Assim, duas variáveis de mesmo nome em blocos diferentes têm posições independentes. Ao sair do bloco, `POP` libera as posições locais. Um retorno antecipado remove o registro inteiro. A recursão direta cria um registro novo por chamada.

| Instruções | Efeito |
|---|---|
| `PUSH`, `POP`, `LOADL`, `LOAD`, `STORE` | Reservar ou liberar posições, empilhar literal, ler e gravar |
| `CONV`, `BINARY`, `NEG`, `NOT` | Alargamento numérico, operadores binários, menos unário e negação |
| `JUMP`, `JUMPIF_FALSE`, `JUMPIF_TRUE` | Desvios de seleção, repetição e curto-circuito de `and` e `or` |
| `CALL`, `RETURN`, `HALT` | Chamada, retorno e parada |
| `READ`, `PRINT` | Ler uma linha como string e imprimir um valor seguido de quebra de linha |

A divisão de inteiros trunca em direção a zero. Literais inteiros são `int` e reais são `float`, conforme o CP5. O uso de uma variável possivelmente sem valor gera aviso. A máquina inicia a posição com zero, falso ou string vazia, conforme o tipo. A gramática permite funções globais com recursão direta e exige declaração antes do uso.

## Recompilar e testar

Na raiz, com JDK 17+ e Bash, é possível recompilar e testar sem baixar dependências.

```bash
mkdir -p out/main out/test dist
javac --release 17 -encoding UTF-8 -d out/main $(find src/main/java -name '*.java')
javac --release 17 -encoding UTF-8 -cp out/main -d out/test src/test/java/*SmokeTest.java
for teste in Cp3SmokeTest Cp4SmokeTest Cp5SmokeTest FinalSmokeTest; do
    java -ea -cp out/main:out/test "$teste" || exit 1
done
jar --create --file dist/compilador.jar --main-class com.compiladores.Main -C out/main .
```

Com Maven e as dependências disponíveis, use `mvn test` para executar também os testes JUnit. O arquivo `FinalSmokeTest.java` cobre os cinco exemplos, recursão, escopos, laços, conversões, entrada, saída, curto-circuito e bloqueio da geração. O arquivo `CodeGeneratorTest.java` integra a suíte final ao JUnit.
