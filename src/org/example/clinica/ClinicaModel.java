package org.example.clinica;

import desmoj.core.dist.ContDistExponential;
import desmoj.core.dist.ContDistNormal;
import desmoj.core.simulator.Model;
import desmoj.core.simulator.ProcessQueue;
import desmoj.core.simulator.TimeSpan;

@SuppressWarnings("unchecked")
public class    ClinicaModel extends Model {

    // parâmetros de cenário
    private int numConsultorios;
    private boolean priorizacao;
    private boolean triagemEletronica;
    private boolean filaUnica;
    // *** NOVO PARÂMETRO ***
    private double mediaMinutosEntreChegadas;

    // filas por consultório
    private ProcessQueue<Paciente>[] filas;
    private boolean[] consultorioOcupado;

    // distribuições
    private ContDistExponential distChegadas;
    private ContDistNormal distAtendimentoLeve;
    private ContDistNormal distAtendimentoUrgente;

    // métricas
    private int[] maxFilaConsultorio;
    // Métricas separadas por tipo de paciente
    private long[] qtdAtendidosUrgente;
    private double[] somaTempoEsperaUrgente;
    private long[] qtdAtendidosLeve;
    private double[] somaTempoEsperaLeve;

    public ClinicaModel(Model owner,
                        String name,
                        boolean showInReport,
                        boolean showInTrace,
                        int numConsultorios,
                        boolean priorizacao,
                        boolean triagemEletronica,
                        boolean filaUnica,
                        // *** NOVO PARÂMETRO NO CONSTRUTOR ***
                        double mediaMinutosEntreChegadas) {
        super(owner, name, showInReport, showInTrace);
        this.numConsultorios = numConsultorios;
        this.priorizacao = priorizacao;
        this.triagemEletronica = triagemEletronica;
        this.filaUnica = filaUnica;
        this.mediaMinutosEntreChegadas = mediaMinutosEntreChegadas;
    }

    @Override
    public String description() {
        return "Modelo de simulacao da Clinica Vida Saudavel usando DESMO-J.";
    }

    @Override
    public void doInitialSchedules() {
        // agenda o gerador de pacientes no tempo 0
        GeradorPacientes gerador = new GeradorPacientes(this, "GeradorPacientes", true);
        gerador.schedule(new TimeSpan(0.0));
    }

    @Override
    public void init() {

        // filas e servidores
        consultorioOcupado = new boolean[numConsultorios];
        maxFilaConsultorio = new int[numConsultorios];

        // Inicializa métricas separadas
        qtdAtendidosUrgente = new long[numConsultorios];
        somaTempoEsperaUrgente = new double[numConsultorios];
        qtdAtendidosLeve = new long[numConsultorios];
        somaTempoEsperaLeve = new double[numConsultorios];

        // *** LÓGICA DE FILA ÚNICA/MÚLTIPLA ***
        filas = (ProcessQueue<Paciente>[]) new ProcessQueue[numConsultorios];

        if (filaUnica) {
            // Fila única: Apenas a fila [0] é usada para entrada
            filas[0] = new ProcessQueue<Paciente>(this, "FilaUnica", true, true);
            // As outras (1..N-1) são criadas "vazias" (não traçadas/reportadas)
            // para evitar NullPointerException se alguma lógica tentar acessá-las
            // (embora a lógica do Paciente deva impedir isso).
            for (int i = 1; i < numConsultorios; i++) {
                filas[i] = new ProcessQueue<Paciente>(this, "FilaConsultorio_" + (i + 1) + "_unused", false, false);
            }
        } else {
            // Múltiplas filas (comportamento antigo)
            for (int i = 0; i < numConsultorios; i++) {
                filas[i] = new ProcessQueue<Paciente>(this,
                        "FilaConsultorio_" + (i + 1),
                        true,
                        true);
            }
        }

        // Inicializa todos os consultórios e métricas (sempre N)
        for (int i = 0; i < numConsultorios; i++) {
            consultorioOcupado[i] = false;
            maxFilaConsultorio[i] = 0; // Se fila única, só maxFilaConsultorio[0] será usado
            qtdAtendidosUrgente[i] = 0L;
            somaTempoEsperaUrgente[i] = 0.0;
            qtdAtendidosLeve[i] = 0L;
            somaTempoEsperaLeve[i] = 0.0;
        }


        // *** MUDANÇA AQUI ***
        // dist de chegadas: usa o parâmetro do modelo
        distChegadas = new ContDistExponential(this,
                "DistChegadas",
                this.mediaMinutosEntreChegadas, // Usa a variável
                true,
                true);

        // dist de atendimento casos leves
        double mediaLeve = triagemEletronica ? 15.0 : 20.0;
        distAtendimentoLeve = new ContDistNormal(this,
                "DistAtendimentoLeve",
                mediaLeve,
                5.0,
                true,
                true);

        // dist de atendimento casos urgentes
        distAtendimentoUrgente = new ContDistNormal(this,
                "DistAtendimentoUrgente",
                10.0,
                3.0,
                true,
                true);
    }

    // ========= getters de parâmetros / estruturas =========

    public int getNumConsultorios() {
        return numConsultorios;
    }

    public boolean isPriorizacao() {
        return priorizacao;
    }

    public boolean isTriagemEletronica() {
        return triagemEletronica;
    }

    public boolean isFilaUnica() {
        return filaUnica;
    }

    public ProcessQueue<Paciente>[] getFilas() {
        return filas;
    }

    public ContDistExponential getDistChegadas() {
        return distChegadas;
    }

    public ContDistNormal getDistAtendimentoLeve() {
        return distAtendimentoLeve;
    }

    public ContDistNormal getDistAtendimentoUrgente() {
        return distAtendimentoUrgente;
    }

    // ========= lógica de escolha de consultório =========

    /**
     * Escolhe o consultório para o paciente.
     * Se filaUnica = true, retorna 0 (índice da fila única).
     * Se filaUnica = false, retorna o índice da menor fila (0 a N-1).
     */
    public synchronized int escolherConsultorio(boolean urgente) {
        // *** LÓGICA DE FILA ÚNICA ***
        if (filaUnica) {
            return 0; // Todos os pacientes usam a fila no índice 0
        }

        // Lógica antiga (múltiplas filas): sempre o consultório com menor fila.
        int melhor = 0;
        int menorFila = filas[0].size();
        for (int i = 1; i < numConsultorios; i++) {
            int sz = filas[i].size();
            if (sz < menorFila) {
                menorFila = sz;
                melhor = i;
            }
        }
        return melhor;
    }

    // ========= controle de servidor =========

    public synchronized boolean isConsultorioOcupado(int idx) {
        return consultorioOcupado[idx];
    }

    public synchronized void setConsultorioOcupado(int idx, boolean ocupado) {
        consultorioOcupado[idx] = ocupado;
    }

    // ========= métricas =========

    /**
     * Atualiza o tamanho máximo da fila.
     * Se filaUnica=true, idxConsultorio será sempre 0.
     */
    public synchronized void atualizarMaxFila(int idxConsultorio, int tamanhoFilaAtual) {
        if (tamanhoFilaAtual > maxFilaConsultorio[idxConsultorio]) {
            maxFilaConsultorio[idxConsultorio] = tamanhoFilaAtual;
        }
    }

    /**
     * Registra o tempo de espera, separando por tipo de paciente.
     * O idxConsultorio é o do SERVIDOR que atendeu.
     */
    public synchronized void registrarTempoEspera(int idxConsultorio, double tempoEspera, boolean isUrgente) {
        if (isUrgente) {
            somaTempoEsperaUrgente[idxConsultorio] += tempoEspera;
            qtdAtendidosUrgente[idxConsultorio]++;
        } else {
            somaTempoEsperaLeve[idxConsultorio] += tempoEspera;
            qtdAtendidosLeve[idxConsultorio]++;
        }
    }

    public int[] getMaxFilaConsultorio() {
        return maxFilaConsultorio;
    }

    // --- Getters para estatísticas ---

    public long[] getQtdAtendidosUrgente() {
        return qtdAtendidosUrgente;
    }

    public long[] getQtdAtendidosLeve() {
        return qtdAtendidosLeve;
    }

    // Retorna o total (Urgente + Leve)
    public long[] getQtdAtendidos() {
        long[] total = new long[numConsultorios];
        for (int i = 0; i < numConsultorios; i++) {
            total[i] = qtdAtendidosUrgente[i] + qtdAtendidosLeve[i];
        }
        return total;
    }

    // Retorna a média por consultório (Total)
    public double[] getTempoMedioEsperaPorConsultorio() {
        double[] medias = new double[numConsultorios];
        for (int i = 0; i < numConsultorios; i++) {
            long totalQtd = qtdAtendidosUrgente[i] + qtdAtendidosLeve[i];
            double totalSoma = somaTempoEsperaUrgente[i] + somaTempoEsperaLeve[i];
            if (totalQtd > 0) {
                medias[i] = totalSoma / totalQtd;
            } else {
                medias[i] = 0.0;
            }
        }
        return medias;
    }

    // Retorna a média por consultório (Urgente)
    public double[] getTempoMedioEsperaUrgente() {
        double[] medias = new double[numConsultorios];
        for (int i = 0; i < numConsultorios; i++) {
            if (qtdAtendidosUrgente[i] > 0) {
                medias[i] = somaTempoEsperaUrgente[i] / qtdAtendidosUrgente[i];
            } else {
                medias[i] = 0.0;
            }
        }
        return medias;
    }

    // Retorna a média por consultório (Leve)
    public double[] getTempoMedioEsperaLeve() {
        double[] medias = new double[numConsultorios];
        for (int i = 0; i < numConsultorios; i++) {
            if (qtdAtendidosLeve[i] > 0) {
                medias[i] = somaTempoEsperaLeve[i] / qtdAtendidosLeve[i];
            } else {
                medias[i] = 0.0;
            }
        }
        return medias;
    }
}