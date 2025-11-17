package org.example.clinica;

import co.paralleluniverse.fibers.SuspendExecution;
import desmoj.core.simulator.ProcessQueue;
import desmoj.core.simulator.SimProcess;
import desmoj.core.simulator.TimeSpan;

public class Paciente extends SimProcess {

    private final boolean urgente;

    public Paciente(ClinicaModel owner, String name, boolean showInTrace, boolean urgente) {
        super(owner, name, showInTrace);
        this.urgente = urgente;
    }

    @Override
    public void lifeCycle() throws SuspendExecution {
        ClinicaModel model = (ClinicaModel) getModel();

        double tempoChegada = presentTime().getTimeAsDouble();

        // 1. escolhe a FILA (se múltiplas) ou a fila 0 (se única)
        int idxFila = model.escolherConsultorio(urgente);
        ProcessQueue<Paciente> fila = model.getFilas()[idxFila];

        // 2. entra na fila
        fila.insert(this);
        // Atualiza a métrica de tamanho máximo para a fila em que entrou
        model.atualizarMaxFila(idxFila, fila.size());

        // 3. Espera sua vez E servidor livre
        int idxConsultorioAtendimento = -1;

        if (model.isFilaUnica()) {
            // *** LÓGICA DE FILA ÚNICA ***
            // Espera ser o primeiro da fila E ter QUALQUER consultório livre
            while (true) {
                boolean algumConsultorioLivre = false;
                // Procura um consultório livre
                for (int i = 0; i < model.getNumConsultorios(); i++) {
                    if (!model.isConsultorioOcupado(i)) {
                        algumConsultorioLivre = true;
                        idxConsultorioAtendimento = i; // Encontrou o consultório 'i'
                        break;
                    }
                }

                // Se é o primeiro da fila E achou um consultório livre, pode sair
                if (fila.first() == this && algumConsultorioLivre) {
                    break;
                }

                // Se não, dorme (passivate)
                passivate();
            }

        } else {
            // *** LÓGICA DE MÚLTIPLAS FILAS (Antiga) ***
            // A fila [i] corresponde ao consultório [i]
            idxConsultorioAtendimento = idxFila;

            // Espera ser o primeiro da fila E o SEU consultório estar livre
            while (fila.first() != this || model.isConsultorioOcupado(idxConsultorioAtendimento)) {
                passivate();
            }
        }


        // 4. Sai da fila para atendimento
        fila.remove(this);
        double inicioAtendimento = presentTime().getTimeAsDouble();
        double tempoEspera = inicioAtendimento - tempoChegada;

        // 5. Registra métricas (usando o índice do consultório que ATENDEU)
        model.registrarTempoEspera(idxConsultorioAtendimento, tempoEspera, this.urgente);

        // 6. Ocupa o consultório
        model.setConsultorioOcupado(idxConsultorioAtendimento, true);

        // 7. tempo de atendimento
        double tempoAtendimento;
        if (urgente) {
            tempoAtendimento = model.getDistAtendimentoUrgente().sample();
        } else {
            tempoAtendimento = model.getDistAtendimentoLeve().sample();
        }

        hold(new TimeSpan(tempoAtendimento));

        // 8. libera consultório
        model.setConsultorioOcupado(idxConsultorioAtendimento, false);

        // 9. acorda próximo da fila, se houver
        // (tanto em fila única quanto múltipla, só precisa acordar o próximo da MESMA fila)
        if (!fila.isEmpty()) {
            Paciente prox = fila.first();
            prox.activate();
        }
    }

    public boolean isUrgente() {
        return urgente;
    }
}