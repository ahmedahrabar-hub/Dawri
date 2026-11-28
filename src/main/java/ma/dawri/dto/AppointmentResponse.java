package ma.dawri.dto;

import ma.dawri.entity.Appointment;
import ma.dawri.entity.AppointmentStatus;
import java.time.Instant;

public record AppointmentResponse(String accessToken, AppointmentStatus status, String branchName, Long branchId,
                                  String serviceName, Instant startsAt, Instant endsAt, boolean canCancel,
                                  String ticketAccessToken, String ticketNumber, boolean closedForDate) {
    public static AppointmentResponse of(Appointment appointment, Instant maintenant) {
        return of(appointment, maintenant, false);
    }

    public static AppointmentResponse of(Appointment appointment, Instant maintenant, boolean closedForDate) {
        var ticket = appointment.getTicket();
        var service = appointment.getServiceType();
        return new AppointmentResponse(appointment.getAccessToken(), appointment.getStatus(), service.getBranch().getName(),
                service.getBranch().getId(), service.getName(), appointment.getStartsAt(), appointment.getEndsAt(),
                appointment.peutAnnuler(maintenant), ticket == null ? null : ticket.getAccessToken(),
                ticket == null ? null : ticket.getNumber(), closedForDate);
    }
}
