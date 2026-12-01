package fr.tilleuls.mediatheque.reservation;

import fr.tilleuls.mediatheque.emprunt.EmpruntRepository;
import fr.tilleuls.mediatheque.model.Adherent;
import fr.tilleuls.mediatheque.model.Categorie;
import fr.tilleuls.mediatheque.model.Document;
import fr.tilleuls.mediatheque.model.Reservation;
import fr.tilleuls.mediatheque.model.StatutReservation;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ServiceReservation {

    private final ReservationRepository reservations;
    private final EmpruntRepository emprunts;
    private final Clock horloge;

    public ServiceReservation(ReservationRepository reservations,
                              EmpruntRepository emprunts,
                              Clock horloge) {
        this.reservations = reservations;
        this.emprunts = emprunts;
        this.horloge = horloge;
    }

    /** US 1 : un adhérent réserve un document emprunté. */
    public Reservation reserver(Adherent adherent, Document document) {
        if (!emprunts.estEmprunte(document.code())) {
            throw new ReservationRefuseeException(
                    "Le document " + document.code() + " n'est pas emprunté actuellement");
        }

        boolean dejaReserve = reservations.deLAdherent(adherent.numero()).stream()
                .filter(reservation -> reservation.document().code().equals(document.code()))
                .anyMatch(reservation -> reservation.statut() != StatutReservation.EXPIREE);
        if (dejaReserve) {
            throw new ReservationRefuseeException(
                    "L'adhérent " + adherent.numero() + " réserve déjà le document " + document.code());
        }

        int quota = adherent.categorie() == Categorie.ENFANT ? 1 : 3;
        long reservationsEnCours = reservations.deLAdherent(adherent.numero()).stream()
                .filter(reservation -> reservation.statut() == StatutReservation.EN_ATTENTE
                        || reservation.statut() == StatutReservation.DISPONIBLE)
                .count();
        if (reservationsEnCours >= quota) {
            throw new ReservationRefuseeException(
                    "Quota atteint : " + quota + " réservation" + (quota > 1 ? "s" : "") + " maximum");
        }

        Reservation reservation = new Reservation(adherent, document, LocalDate.now(horloge));
        reservations.enregistrer(reservation);
        return reservation;
    }

    /** US 2 : la plus ancienne réservation attendue devient disponible au retour. */
    public Optional<Reservation> documentRendu(Document document) {
        Optional<Reservation> premiere = reservations.duDocument(document.code()).stream()
                .filter(reservation -> reservation.statut() == StatutReservation.EN_ATTENTE)
                .findFirst();

        if (premiere.isEmpty()) {
            return Optional.empty();
        }

        Reservation reservation = premiere.get();
        reservation.mettreADisposition(dateLimiteRetrait(LocalDate.now(horloge)));
        return Optional.of(reservation);
    }

    /** US 3 : expire les retraits échus et active la réservation suivante. */
    public List<Reservation> expirerReservations() {
        LocalDate aujourdHui = LocalDate.now(horloge);
        List<Reservation> expirees = new ArrayList<>();

        for (Reservation reservation : List.copyOf(reservations.toutes())) {
            if (reservation.statut() != StatutReservation.DISPONIBLE
                    || reservation.dateLimiteRetrait() == null
                    || !aujourdHui.isAfter(reservation.dateLimiteRetrait())) {
                continue;
            }

            reservation.expirer();
            expirees.add(reservation);

            reservations.duDocument(reservation.document().code()).stream()
                    .filter(suivante -> suivante.statut() == StatutReservation.EN_ATTENTE)
                    .findFirst()
                    .ifPresent(suivante -> suivante.mettreADisposition(
                            dateLimiteRetrait(aujourdHui)));
        }

        return expirees;
    }

    private static LocalDate dateLimiteRetrait(LocalDate date) {
        LocalDate limite = date.plusDays(3);
        while (limite.getDayOfWeek() == DayOfWeek.SUNDAY
                || limite.getDayOfWeek() == DayOfWeek.MONDAY) {
            limite = limite.plusDays(1);
        }
        return limite;
    }
}
