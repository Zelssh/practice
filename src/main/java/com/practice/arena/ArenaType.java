package com.practice.arena;

public enum ArenaType {
    /** Arena normal: no se puede construir, se permiten perlas. */
    NORMAL("Normal"),
    /** Arena UHC: se puede construir y el mapa se reinicia al terminar el match. */
    UHC("UHC"),
    /** Citadel (HCF): sin perlas; se las quita de los inventarios automaticamente. */
    CITADEL("Citadel"),
    /** Plataforma de Sumo (se pierde al caer al agua o al vacio). */
    SUMO("Sumo"),
    /** Mapa para TeamFights de party (HCF). Solo estos (y Citadel) aparecen en el menu de TeamFight. */
    TEAMFIGHT("TeamFight");

    private final String display;

    ArenaType(String display) { this.display = display; }

    public String getDisplay() { return display; }

    /** true si se puede usar para TeamFights de party (TEAMFIGHT, o CITADEL que es el mapa HCF sin perlas). */
    public boolean isTeamFightMap() { return this == TEAMFIGHT || this == CITADEL; }

    public static ArenaType parse(String s) {
        if (s == null) return null;
        try {
            return valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
