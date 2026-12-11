package equiply.service;

import equiply.model.Reservation;

/**
 * Remembers one admin decision (approve/reject) made on a reservation so
 * it can later be undone. Pushed onto DataStore's SimpleStack every time
 * an administrator approves or rejects a reservation request.
 *
 * newStatus is stored so Undo can detect a STALE action: if the
 * reservation has moved on since (e.g. it was approved, then checked
 * out), blindly restoring "Pending" would corrupt the records.
 */
public class AdminAction {

    private final Reservation reservation;
    private final String previousStatus;
    private final String newStatus;

    public AdminAction(Reservation reservation, String previousStatus, String newStatus) {
        this.reservation = reservation;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
    }

    public Reservation getReservation() { return reservation; }

    public String getPreviousStatus() { return previousStatus; }

    public String getNewStatus() { return newStatus; }
}
