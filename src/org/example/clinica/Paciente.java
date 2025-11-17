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

        // escolhe consultório e fila
        int idxConsultorio = model.escolherConsultorio(urgente);
        ProcessQueue<Paciente> fila = model.getFilas()[idxConsultorio];

        // entra na fila
        fila.insert(this);
        model.atualizarMaxFila(idxConsultorio, fila.size());

        // espera sua vez e servidor livre
        while (fila.first() != this || model.isConsultorioOcupado(idxConsultorio)) {
            passivate();
        }

        // sai da fila para atendimento
        fila.remove(this);
        double inicioAtendimento = presentTime().getTimeAsDouble();
        double tempoEspera = inicioAtendimento - tempoChegada;

        // *** MODIFICAÇÃO AQUI ***
        // Informa ao modelo o tempo de espera e se era urgente
        model.registrarTempoEspera(idxConsultorio, tempoEspera, this.urgente);

        model.setConsultorioOcupado(idxConsultorio, true);

        // tempo de atendimento
        double tempoAtendimento;
        if (urgente) {
            tempoAtendimento = model.getDistAtendimentoUrgente().sample();
        } else {
            tempoAtendimento = model.getDistAtendimentoLeve().sample();
        }

        hold(new TimeSpan(tempoAtendimento));

        // libera consultório
        model.setConsultorioOcupado(idxConsultorio, false);

        // acorda próximo da fila, se houver
        if (!fila.isEmpty()) {
            Paciente prox = fila.first();
            prox.activate();
        }
    }

    public boolean isUrgente() {
        return urgente;
    }
}