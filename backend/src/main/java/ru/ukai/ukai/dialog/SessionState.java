package ru.ukai.ukai.dialog;

import java.util.ArrayList;
import java.util.List;

/** Состояние диалога канала с жителем (хранится в channel_sessions.state). */
public class SessionState {

    public enum Phase {
        COLLECTING, CONFIRM, DONE
    }

    public record Turn(String speaker, String text) {
    }

    private Phase phase = Phase.COLLECTING;
    private DialogSlots slots = new DialogSlots(null, null, null, null, null, null, null, null);
    private List<Turn> turns = new ArrayList<>();
    private boolean apartmentAsked;
    private boolean contactAsked;
    private String pendingIntent;

    public Phase getPhase() {
        return phase;
    }

    public void setPhase(Phase phase) {
        this.phase = phase;
    }

    public DialogSlots getSlots() {
        return slots;
    }

    public void setSlots(DialogSlots slots) {
        this.slots = slots;
    }

    public List<Turn> getTurns() {
        return turns != null ? turns : new ArrayList<>();
    }

    public void setTurns(List<Turn> turns) {
        this.turns = turns;
    }

    public void addTurn(String speaker, String text) {
        if (turns == null) {
            turns = new ArrayList<>();
        }
        turns.add(new Turn(speaker, text));
        if (turns.size() > 60) {
            turns.removeFirst();
        }
    }

    public boolean isApartmentAsked() {
        return apartmentAsked;
    }

    public void setApartmentAsked(boolean apartmentAsked) {
        this.apartmentAsked = apartmentAsked;
    }

    public boolean isContactAsked() {
        return contactAsked;
    }

    public void setContactAsked(boolean contactAsked) {
        this.contactAsked = contactAsked;
    }

    public String getPendingIntent() {
        return pendingIntent;
    }

    public void setPendingIntent(String pendingIntent) {
        this.pendingIntent = pendingIntent;
    }

    public String transcriptFullText() {
        StringBuilder sb = new StringBuilder();
        for (Turn t : getTurns()) {
            sb.append("resident".equals(t.speaker()) ? "Житель" : "Оператор")
                    .append(": ").append(t.text()).append("\n");
        }
        return sb.toString().trim();
    }

    public void reset() {
        phase = Phase.COLLECTING;
        slots = new DialogSlots(null, null, slots.name(), slots.phone(), null, null, null, null);
        turns = new ArrayList<>();
        apartmentAsked = false;
        contactAsked = false;
        pendingIntent = null;
    }
}
