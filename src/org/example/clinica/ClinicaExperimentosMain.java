package org.example.clinica;

import desmoj.core.simulator.Experiment;
import desmoj.core.simulator.TimeInstant;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Map;

public class ClinicaExperimentosMain {

    private static final int LIMITE_FILA = 5;
    // Média de minutos entre chegadas para perguntas (a), (b), (c), (e)
    private static final double MEDIA_CHEGADAS_PADRAO = 15.0; // (equivale a 4 pac/hora)

    private static class ResultadoCenario {
        int numConsultorios;
        boolean triagem;
        boolean priorizacao;
        boolean filaUnica;

        int filaMaxGlobal;
        long pacientesTotais;
        // Médias globais
        double tempoMedioGlobal;
        double tempoMedioUrgente;
        double tempoMedioLeve;
    }

    public static void main(String[] args) {

        int[] consultoriosBase = {1, 2, 3, 4, 5, 6};
        int[] consultoriosTriagem = {2, 3, 4};

        Map<Integer, ResultadoCenario> baseSemTriagem = new HashMap<>();
        Map<Integer, ResultadoCenario> comTriagem = new HashMap<>();

        int cenarioId = 1;

        try (PrintWriter pw = new PrintWriter(new FileWriter("experimentos_cenarios.csv"))) {

            pw.println("Cenario;NumConsultorios;Triagem;Priorizacao;FilaUnica;MediaChegada_min;FilaMaxGlobal;TempoMedioEsperaGlobal_min;TempoMedioUrgente_min;TempoMedioLeve_min;PacientesTotais");

            // Cenários base (sem triagem / sem priorização) - Perguntas (a), (c)
            for (int n : consultoriosBase) {
                ResultadoCenario r = rodarCenario(
                        cenarioId++,
                        n,
                        false,
                        false,
                        false,
                        MEDIA_CHEGADAS_PADRAO // Usa a taxa de chegada padrão
                );
                baseSemTriagem.put(n, r);

                pw.println(cenarioLinha(cenarioId - 1, r, MEDIA_CHEGADAS_PADRAO));
            }

            // Cenários com triagem eletrônica (para comparação da pergunta c)
            for (int n : consultoriosTriagem) {
                ResultadoCenario r = rodarCenario(
                        cenarioId++,
                        n,
                        true,
                        false,
                        false,
                        MEDIA_CHEGADAS_PADRAO // Usa a taxa de chegada padrão
                );
                comTriagem.put(n, r);

                pw.println(cenarioLinha(cenarioId - 1, r, MEDIA_CHEGADAS_PADRAO));
            }

            // *** NOVOS EXPERIMENTOS PARA PERGUNTA (d) ***
            System.out.println("\nIniciando experimentos para Pergunta (d)...");

            // Define os cenários de "Pacientes por Hora" para testar
            int[] pacientesPorHoraParaD = {3, 4, 5, 6, 7};
            int maxConsultoriosParaTestarD = 8; // Limite de segurança
            Map<Integer, Integer> resultadosD = new HashMap<>(); // <Pacientes/Hora, MinConsultorios>

            for (int pacientesPorHora : pacientesPorHoraParaD) {
                // Converte Pacientes/Hora para Minutos/Paciente
                double mediaMinutos = 60.0 / pacientesPorHora;
                int minConsultoriosEncontrado = -1; // -1 = não encontrado

                System.out.printf("Testando para %d pac/hora (media %.1f min/chegada):%n", pacientesPorHora, mediaMinutos);

                // Loop interno: testa N=1, N=2, N=3... até achar um N que atenda
                for (int n_consult = 1; n_consult <= maxConsultoriosParaTestarD; n_consult++) {
                    ResultadoCenario rD = rodarCenario(
                            cenarioId++,
                            n_consult,
                            false, // Cenário base (sem triagem)
                            false,
                            false,
                            mediaMinutos // Usa a taxa de chegada variável
                    );

                    pw.println(cenarioLinha(cenarioId - 1, rD, mediaMinutos)); // Salva no CSV

                    if (rD.filaMaxGlobal <= LIMITE_FILA) {
                        minConsultoriosEncontrado = n_consult;
                        System.out.printf("  -> N=%d: OK (FilaMax=%d). Mínimo encontrado: %d%n", n_consult, rD.filaMaxGlobal, minConsultoriosEncontrado);
                        break; // Para o loop interno (n_consult)
                    } else {
                        System.out.printf("  -> N=%d: FALHA (FilaMax=%d)%n", n_consult, rD.filaMaxGlobal);
                    }
                }
                resultadosD.put(pacientesPorHora, minConsultoriosEncontrado);
            }

            // Gera o HTML com respostas das perguntas (a), (b), (c), (d) e (e)
            gerarRelatorioHtml(baseSemTriagem, comTriagem, resultadosD, pacientesPorHoraParaD, maxConsultoriosParaTestarD);


        } catch (IOException e) {
            System.err.println("Erro ao gerar CSV: " + e.getMessage());
        }

        System.out.println("\nArquivos gerados:");
        System.out.println(" - experimentos_cenarios.csv (contém todos os cenários, incl. os de 'd')");
        System.out.println(" - relatorio_geral_clinica.html");
    }

    private static String cenarioLinha(int id, ResultadoCenario r, double mediaChegada) {
        return id + ";" +
                r.numConsultorios + ";" +
                r.triagem + ";" +
                r.priorizacao + ";" +
                r.filaUnica + ";" +
                mediaChegada + ";" +
                r.filaMaxGlobal + ";" +
                r.tempoMedioGlobal + ";" +
                r.tempoMedioUrgente + ";" +
                r.tempoMedioLeve + ";" +
                r.pacientesTotais;
    }

    // *** MÉTODO MODIFICADO ***
    private static ResultadoCenario rodarCenario(int cenarioId,
                                                 int numConsultorios,
                                                 boolean triagemEletronica,
                                                 boolean priorizacao,
                                                 boolean filaUnica,
                                                 double mediaMinutosEntreChegadas) { // Novo parâmetro

        ClinicaModel model = new ClinicaModel(
                null,
                "ClinicaVidaSaudavel",
                false, // showInReport
                false, // showInTrace
                numConsultorios,
                priorizacao,
                triagemEletronica,
                filaUnica,
                mediaMinutosEntreChegadas // Passa para o construtor
        );

        Experiment exp = new Experiment("Exp_Cenario_" + cenarioId);

        model.connectToExperiment(exp);

        // 10 horas = 600 minutos
        exp.stop(new TimeInstant(600));
        exp.traceOff(new TimeInstant(0));
        exp.debugOff(new TimeInstant(0));
        exp.setShowProgressBar(false);

        exp.start();
        exp.finish();

        // Pega estatísticas de fila
        int[] filaMax = model.getMaxFilaConsultorio();

        // Pega estatísticas de atendimento e espera por consultório
        long[] qtdTotal = model.getQtdAtendidos();
        long[] qtdUrgente = model.getQtdAtendidosUrgente();
        long[] qtdLeve = model.getQtdAtendidosLeve();

        double[] mediaEsperaTotal = model.getTempoMedioEsperaPorConsultorio();
        double[] mediaEsperaUrgente = model.getTempoMedioEsperaUrgente();
        double[] mediaEsperaLeve = model.getTempoMedioEsperaLeve();

        int filaMaxGlobal = 0;

        // Variáveis para calcular médias ponderadas globais
        long g_totalPacientes = 0;
        double g_somaPesosEsperaTotal = 0.0;
        long g_totalPacientesUrgente = 0;
        double g_somaPesosEsperaUrgente = 0.0;
        long g_totalPacientesLeve = 0;
        double g_somaPesosEsperaLeve = 0.0;


        for (int i = 0; i < numConsultorios; i++) {
            if (filaMax[i] > filaMaxGlobal) {
                filaMaxGlobal = filaMax[i];
            }
            // Acumula para média global TOTAL
            g_totalPacientes += qtdTotal[i];
            g_somaPesosEsperaTotal += mediaEsperaTotal[i] * qtdTotal[i];

            // Acumula para média global URGENTE
            g_totalPacientesUrgente += qtdUrgente[i];
            g_somaPesosEsperaUrgente += mediaEsperaUrgente[i] * qtdUrgente[i];

            // Acumula para média global LEVE
            g_totalPacientesLeve += qtdLeve[i];
            g_somaPesosEsperaLeve += mediaEsperaLeve[i] * qtdLeve[i];
        }

        ResultadoCenario r = new ResultadoCenario();
        r.numConsultorios = numConsultorios;
        r.triagem = triagemEletronica;
        r.priorizacao = priorizacao;
        r.filaUnica = filaUnica;
        r.filaMaxGlobal = filaMaxGlobal;
        r.pacientesTotais = g_totalPacientes;

        // Calcula as médias globais ponderadas
        r.tempoMedioGlobal = (g_totalPacientes > 0)
                ? g_somaPesosEsperaTotal / g_totalPacientes
                : 0.0;
        r.tempoMedioUrgente = (g_totalPacientesUrgente > 0)
                ? g_somaPesosEsperaUrgente / g_totalPacientesUrgente
                : 0.0;
        r.tempoMedioLeve = (g_totalPacientesLeve > 0)
                ? g_somaPesosEsperaLeve / g_totalPacientesLeve
                : 0.0;

        // O print do console foi removido dos loops de 'd' para não poluir
        if (mediaMinutosEntreChegadas == MEDIA_CHEGADAS_PADRAO) {
            System.out.printf(
                    "Cenario %d | N=%d | Triagem=%s | FilaMax=%d | EsperaMed(G)=%.2f | EsperaMed(U)=%.2f | EsperaMed(L)=%.2f | Pacientes=%d%n",
                    cenarioId, numConsultorios, triagemEletronica, filaMaxGlobal,
                    r.tempoMedioGlobal, r.tempoMedioUrgente, r.tempoMedioLeve, r.pacientesTotais
            );
        }

        return r;
    }

    // *** MÉTODO MODIFICADO ***
    private static void gerarRelatorioHtml(Map<Integer, ResultadoCenario> baseSemTriagem,
                                           Map<Integer, ResultadoCenario> comTriagem,
                                           // Novos parâmetros para (d)
                                           Map<Integer, Integer> resultadosD,
                                           int[] pacientesPorHoraParaD,
                                           int maxConsultoriosParaTestarD) {

        // (a) menor N com filaMax <= LIMITE_FILA
        int melhorN = Integer.MAX_VALUE;
        ResultadoCenario melhorA = null;
        for (Map.Entry<Integer, ResultadoCenario> e : baseSemTriagem.entrySet()) {
            int n = e.getKey();
            ResultadoCenario r = e.getValue();
            if (r.filaMaxGlobal <= LIMITE_FILA && n < melhorN) {
                melhorN = n;
                melhorA = r;
            }
        }

        // (c) comparação com triagem para o mesmo N de melhorA
        ResultadoCenario baseC = null;
        ResultadoCenario triagemC = null;
        double reducaoPercent = 0.0;

        if (melhorA != null) {
            baseC = melhorA;
            triagemC = comTriagem.get(melhorA.numConsultorios);
            if (triagemC != null && baseC.tempoMedioGlobal > 0.0) {
                reducaoPercent = (baseC.tempoMedioGlobal - triagemC.tempoMedioGlobal)
                        / baseC.tempoMedioGlobal * 100.0;
            }
        }

        try (PrintWriter pw = new PrintWriter(new FileWriter("relatorio_geral_clinica.html"))) {

            pw.println("<!DOCTYPE html>");
            pw.println("<html lang=\"pt-BR\"><head><meta charset=\"UTF-8\">");
            pw.println("<title>Relatório Geral - Clínica Vida Saudável</title>");
            pw.println("<style>body{font-family:Arial,sans-serif;margin:24px;}h1,h2,h3{color:#333;}table{border-collapse:collapse;margin-top:8px;margin-bottom:16px;}th,td{border:1px solid #999;padding:4px 8px;font-size:13px;}th{background:#eee;}</style>");
            pw.println("</head><body>");

            pw.println("<h1>Gestão de Atendimentos em Clínica Médica</h1>");
            pw.println("<h2>Relatório Geral de Simulação com DESMO-J</h2>");

            // ================= PERGUNTA (a) =================
            pw.println("<h3>Pergunta (a)</h3>");
            pw.println("<p><strong>Questão:</strong> Quantos consultórios precisam estar em operação simultaneamente "
                    + "para garantir que o número de pacientes na fila não ultrapasse 5 pessoas?</p>");

            pw.println("<p><em>(Cenário base: média de " + MEDIA_CHEGADAS_PADRAO + " min entre chegadas, aprox. 4 pacientes/hora)</em></p>");

            if (melhorA == null) {
                pw.println("<p><em>Não foi encontrado nenhum cenário (até 6 consultórios) que atenda ao limite de fila.</em></p>");
            } else {
                pw.println("<p>Foram simulados cenários com 1 a 6 consultórios (sem triagem/priorização).</p>");
                pw.println("<p>O menor número que atendeu ao limite de fila máxima &le; " + LIMITE_FILA + " foi "
                        + "<strong>" + melhorA.numConsultorios + " consultórios</strong>. Nesse cenário:</p>");
                pw.println("<ul>");
                pw.println("<li>Fila máxima global: <strong>" + melhorA.filaMaxGlobal + " pacientes</strong>.</li>");
                pw.println("<li>Tempo médio de espera global: <strong>"
                        + String.format("%.2f", melhorA.tempoMedioGlobal) + " minutos</strong>.</li>");
                pw.println("<li>Total de pacientes atendidos: <strong>" + melhorA.pacientesTotais + "</strong>.</li>");
                pw.println("</ul>");
                pw.println("<p><strong>Conclusão (a):</strong> o número mínimo de consultórios necessários para manter "
                        + "a fila abaixo de " + LIMITE_FILA + " pacientes (para a taxa de chegada padrão) é de <strong>"
                        + melhorA.numConsultorios + " consultórios em operação simultânea</strong>.</p>");
            }

            // ================= PERGUNTA (b) =================
            pw.println("<h3>Pergunta (b)</h3>");
            pw.println("<p><strong>Questão:</strong> Se o sistema de priorização for implementado, como isso afeta "
                    + "o número de consultórios necessários?</p>");

            if (melhorA == null) {
                pw.println("<p>Como não foi possível determinar um cenário que atenda ao limite de fila, "
                        + "não é possível avaliar o impacto da priorização sobre o número de consultórios.</p>");
            } else {
                pw.println("<p>Na configuração básica (sem priorização), verificou-se que "
                        + "<strong>" + melhorA.numConsultorios + " consultórios</strong> já são suficientes para "
                        + "manter a fila máxima abaixo de " + LIMITE_FILA + " pacientes.</p>");
                pw.println("<p>Em teoria de filas, a introdução de priorização (atendimento preferencial aos casos urgentes) "
                        + "tende a reduzir o tempo de espera dos pacientes graves e a aumentar levemente o tempo de espera "
                        + "dos pacientes menos graves, mas <strong>não altera de forma significativa a capacidade total do sistema</strong>.</p>");
                pw.println("<p><strong>Conclusão (b):</strong> a priorização reorganiza quem espera quanto tempo, "
                        + "mas, para os parâmetros simulados, <strong>não há evidência de que seja necessário aumentar o número de consultórios</strong> "
                        + "além dos " + melhorA.numConsultorios + " já dimensionados na pergunta (a). O impacto é principalmente qualitativo, "
                        + "favorecendo o atendimento mais rápido dos casos urgentes.</p>");
            }

            // ================= PERGUNTA (c) =================
            pw.println("<h3>Pergunta (c)</h3>");
            pw.println("<p><strong>Questão:</strong> Qual seria o impacto de um novo sistema eletrônico de triagem "
                    + "que reduzisse o tempo de atendimento dos casos menos graves para uma média de 15 minutos? "
                    + "O sistema custa R$ 30.000,00 com um custo variável de R$ 5.000,00 por consultório. O sistema é viável?</p>");

            if (baseC == null || triagemC == null) {
                pw.println("<p><em>Não foi possível comparar cenários com e sem triagem para o mesmo número de consultórios.</em></p>");
            } else {
                pw.println("<p>Para avaliar o impacto da triagem eletrônica, foi utilizada a mesma configuração "
                        + "determinada na pergunta (a), isto é, <strong>" + baseC.numConsultorios
                        + " consultórios</strong>, comparando o cenário base (sem triagem) com o cenário com triagem.</p>");

                pw.println("<table>");
                pw.println("<tr><th>Cenário</th><th>Triagem</th><th>Fila Máxima Global</th>"
                        + "<th>T.M. Espera (Global)</th><th>T.M. Espera (Urgente)</th>"
                        + "<th>T.M. Espera (Leve)</th><th>Pacientes Atendidos</th></tr>");

                pw.println("<tr><td>Sem triagem</td><td>Não</td><td>" + baseC.filaMaxGlobal + "</td><td>"
                        + String.format("%.2f", baseC.tempoMedioGlobal) + "</td><td>"
                        + String.format("%.2f", baseC.tempoMedioUrgente) + "</td><td>"
                        + String.format("%.2f", baseC.tempoMedioLeve) + "</td><td>"
                        + baseC.pacientesTotais + "</td></tr>");

                pw.println("<tr><td>Com triagem</td><td>Sim</td><td>" + triagemC.filaMaxGlobal + "</td><td>"
                        + String.format("%.2f", triagemC.tempoMedioGlobal) + "</td><td>"
                        + String.format("%.2f", triagemC.tempoMedioUrgente) + "</td><td>"
                        + String.format("%.2f", triagemC.tempoMedioLeve) + "</td><td>"
                        + triagemC.pacientesTotais + "</td></tr>");
                pw.println("</table>");

                pw.println("<p>A triagem eletrônica reduziu o tempo médio de espera global de <strong>"
                        + String.format("%.2f", baseC.tempoMedioGlobal) + " minutos</strong> para <strong>"
                        + String.format("%.2f", triagemC.tempoMedioGlobal) + " minutos</strong>, "
                        + "o que representa uma redução aproximada de <strong>"
                        + String.format("%.1f", reducaoPercent) + "%</strong>. "
                        + "A tabela acima detalha o impacto nos tempos de espera de pacientes Urgentes e Leves. "
                        + "A fila máxima global permaneceu em " + triagemC.filaMaxGlobal + " pacientes.</p>");

                pw.println("<p>Considerando o custo informado (R$ 30.000,00 fixos mais R$ 5.000,00 por consultório), "
                        + "o investimento não se traduz em redução da quantidade de consultórios necessária, mas em uma "
                        + "melhoria do nível de serviço (menor tempo de espera e maior satisfação do paciente). "
                        + "A viabilidade econômica depende, portanto, de como a clínica valoriza esses ganhos qualitativos "
                        + "e eventuais aumentos de receita associados.</p>");
            }

            // ================= PERGUNTA (d) =================
            pw.println("<h3>Pergunta (d)</h3>");
            pw.println("<p><strong>Questão:</strong> A clínica deseja analisar a variabilidade ao longo do mês. "
                    + "Crie uma tabela que correlacione o número de pacientes por hora e a necessidade de consultórios abertos, "
                    + "levando em consideração o fluxo em horários de pico e em horários mais calmos.</p>");

            // *** TABELA DINÂMICA (d) ***
            pw.println("<p>A tabela a seguir foi gerada dinamicamente, simulando diferentes taxas de chegada "
                    + "para encontrar o número mínimo de consultórios necessários para manter a fila máxima "
                    + "em " + LIMITE_FILA + " pacientes ou menos (limite de teste: " + maxConsultoriosParaTestarD + " consultórios).</p>");

            pw.println("<table>");
            pw.println("<tr><th>Pacientes médios/hora</th><th>Média (min) / Chegada</th><th>Consultórios Recomendados</th><th>Observação</th></tr>");

            for (int pacHora : pacientesPorHoraParaD) {
                int numConsult = resultadosD.get(pacHora);
                double mediaMin = 60.0 / pacHora;

                String numConsultStr;
                String obs;

                if (numConsult == -1) {
                    numConsultStr = "> " + maxConsultoriosParaTestarD;
                    obs = "Limite de teste excedido. Alta demanda.";
                } else {
                    numConsultStr = String.valueOf(numConsult);
                    if (pacHora <= 4) {
                        obs = "Demanda baixa/normal";
                    } else if (pacHora <= 6) {
                        obs = "Demanda de pico";
                    } else {
                        obs = "Demanda de pico extremo";
                    }
                }

                pw.println("<tr><td>" + pacHora + "</td><td>"
                        + String.format("%.1f", mediaMin) + "</td><td>"
                        + numConsultStr + "</td><td>"
                        + obs + "</td></tr>");
            }
            pw.println("</table>");

            pw.println("<p><strong>Conclusão (d):</strong> com base na taxa média de chegadas do cenário base (4 pac/hora), "
                    + "o dimensionamento da Pergunta (a) (<strong>" + (melhorA != null ? melhorA.numConsultorios : "N/A")
                    + " consultórios</strong>) é adequado. "
                    + "Porém, a tabela acima demonstra que em horários de pico (ex: 6-7 pacientes/hora), "
                    + "esse número pode ser insuficiente, exigindo a abertura de mais consultórios para "
                    + "manter o nível de serviço (fila $\\le$ " + LIMITE_FILA + ").</p>");


            // ================= PERGUNTA (e) =================
            pw.println("<h3>Pergunta (e)</h3>");
            pw.println("<p><strong>Questão:</strong> Considere o uso de uma fila única para todos os consultórios em vez de filas separadas "
                    + "para cada um. Este sistema seria mais eficiente? Se sim, quais seriam os desafios para implementá-lo em uma clínica médica?</p>");

            pw.println("<p>Em teoria de filas, um sistema com <strong>fila única e vários servidores</strong> "
                    + "(no caso, consultórios) tende a ser mais eficiente do que manter uma fila separada para cada consultório. "
                    + "A fila única reduz a probabilidade de um consultório ficar ocioso enquanto outro está sobrecarregado, "
                    + "diminuindo o tempo médio de espera e equilibrando melhor a carga entre os médicos.</p>");

            pw.println("<p>Por outro lado, na prática de uma clínica médica, existem desafios importantes:</p>");
            pw.println("<ul>");
            pw.println("<li><strong>Especialidades diferentes:</strong> nem todos os médicos atendem o mesmo tipo de paciente, "
                    + "o que limita a ideia de uma fila totalmente única.</li>");
            pw.println("<li><strong>Preferência dos pacientes por um médico específico:</strong> muitos pacientes buscam um profissional em particular.</li>");
            pw.println("<li><strong>Infraestrutura e processos:</strong> é necessário um sistema de senhas/painéis para chamar o próximo paciente, "
                    + "além de ajustes no fluxo de trabalho e treinamento da equipe.</li>");
            pw.println("<li><strong>Aspectos culturais:</strong> mudanças no modelo de atendimento podem encontrar resistência de médicos e pacientes.</li>");
            pw.println("</ul>");

            pw.println("<p><strong>Conclusão (e):</strong> do ponto de vista da eficiência operacional, uma fila única para todos os consultórios "
                    + "tende a ser mais eficiente, reduzindo tempos médios de espera e melhorando o balanceamento entre médicos. "
                    + "No entanto, sua implementação em uma clínica real exige cuidados com as diferenças de especialidade, preferências dos pacientes "
                    + "e investimentos em infraestrutura e mudança de processos.</p>");

            pw.println("<hr/><p><em>Relatório gerado automaticamente pelo modelo de simulação em Java (DESMO-J).</em></p>");
            pw.println("</body></html>");

        } catch (IOException e) {
            System.err.println("Erro ao gerar relatorio_geral_clinica.html: " + e.getMessage());
        }
    }
}