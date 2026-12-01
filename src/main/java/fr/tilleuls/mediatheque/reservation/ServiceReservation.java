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
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Réservations de documents. Règles métier : docs/SPEC_RESERVATION.md
 */
public class ServiceReservation {

    private static final int QUOTA_ENFANT = 1;
    private static final int QUOTA_STANDARD = 3;
    private static final int DELAI_RETRAIT_JOURS = 3;

    private final ReservationRepository reservations;
    private final EmpruntRepository emprunts;
    private final Clock horloge;

    public ServiceReservation(ReservationRepository reservations, EmpruntRepository emprunts, Clock horloge) {
        this.reservations = reservations;
        this.emprunts = emprunts;
        this.horloge = horloge;
    }

    /**
     * US 1 : un adhérent réserve un document.
     *
     * @throws ReservationRefuseeException si la réservation n'est pas possible
     */
    public Reservation reserver(Adherent adherent, Document document) {
        if (!emprunts.estEmprunte(document.code())) {
            throw new ReservationRefuseeException(
                    "Le document " + document.code() + " est disponible en rayon : il doit être emprunté directement.");
        }

        List<Reservation> activesAdherent = reservations.deLAdherent(adherent.numero()).stream()
                .filter(reservation -> reservation.statut() != StatutReservation.EXPIREE)
                .toList();

        boolean dejaReserve = activesAdherent.stream()
                .anyMatch(reservation -> reservation.document().code().equals(document.code()));
        if (dejaReserve) {
            throw new ReservationRefuseeException(
                    "L'adhérent " + adherent.numero() + " a déjà une réservation en cours pour le document " + document.code() + ".");
        }

        int quota = adherent.categorie() == Categorie.ENFANT ? QUOTA_ENFANT : QUOTA_STANDARD;
        if (activesAdherent.size() >= quota) {
            throw new ReservationRefuseeException(
                    "Quota de réservations atteint pour l'adhérent " + adherent.numero() + " (" + quota + " maximum).");
        }

        Reservation reservation = new Reservation(adherent, document, LocalDate.now(horloge));
        reservations.enregistrer(reservation);
        return reservation;
    }

    /**
     * US 2 : le document vient d'être rendu à l'accueil.
     *
     * @return la réservation mise à disposition, ou vide si personne n'attendait ce document
     */
    public Optional<Reservation> documentRendu(Document document) {
        return activerProchaineReservation(document.code(), LocalDate.now(horloge));
    }

    /**
     * US 3 : traitement lancé chaque matin par l'accueil.
     *
     * @return les réservations qui viennent d'expirer
     */
    public List<Reservation> expirerReservations() {
        LocalDate aujourdHui = LocalDate.now(horloge);
        List<Reservation> expirees = new ArrayList<>();

        for (Reservation reservation : reservations.toutes()) {
            if (reservation.statut() == StatutReservation.DISPONIBLE
                    && aujourdHui.isAfter(reservation.dateLimiteRetrait())) {
                reservation.expirer();
                expirees.add(reservation);
                activerProchaineReservation(reservation.document().code(), aujourdHui);
            }
        }
        return expirees;
    }

    private Optional<Reservation> activerProchaineReservation(String codeDocument, LocalDate dateReference) {
        Optional<Reservation> prochaine = reservations.duDocument(codeDocument).stream()
                .filter(reservation -> reservation.statut() == StatutReservation.EN_ATTENTE)
                .min(Comparator.comparing(Reservation::dateReservation));

        prochaine.ifPresent(reservation ->
                reservation.mettreADisposition(calculerDateLimiteRetrait(dateReference)));
        return prochaine;
    }

    static LocalDate calculerDateLimiteRetrait(LocalDate dateReference) {
        LocalDate dateLimite = dateReference.plusDays(DELAI_RETRAIT_JOURS);
        if (dateLimite.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return dateLimite.plusDays(2);
        }
        if (dateLimite.getDayOfWeek() == DayOfWeek.MONDAY) {
            return dateLimite.plusDays(1);
        }
        return dateLimite;
    }
}