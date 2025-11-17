package org.example.clinica;

import desmoj.core.simulator.ExternalEvent;
import desmoj.core.simulator.TimeSpan;

import java.util.concurrent.ThreadLocalRandom;

public class GeradorPacientes extends ExternalEvent {

    private final ClinicaModel model;

    public GeradorPacientes(ClinicaModel owner, String name, boolean showInTrace) {
        super(owner, name, showInTrace);
        this.model = owner;
    }

    @Override
    public void eventRoutine() {
        // 30% dos pacientes são urgentes
        boolean urgente = ThreadLocalRandom.current().nextDouble() < 0.3;

        Paciente p = new Paciente(
                model,
                urgente ? "PacienteUrgente" : "PacienteLeve",
                true,
                urgente
        );
        p.activate(); // ativa o processo do paciente

        // agenda próxima chegada (média 15 minutos)
        double intervalo = model.getDistChegadas().sample();
        schedule(new TimeSpan(intervalo));
    }
}
