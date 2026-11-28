package ma.dawri.service;

import ma.dawri.dto.AppointmentResponse;
import ma.dawri.dto.AppointmentSlotsResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateAppointmentRequest;
import java.time.LocalDate;

public interface AppointmentService {
    AppointmentSlotsResponse slots(Long serviceId, LocalDate date);
    AppointmentResponse book(CreateAppointmentRequest request);
    AppointmentResponse get(String token);
    AppointmentResponse cancel(String token);
    AppointmentResponse checkIn(ComptePersonnel agent, String token);
    int marquerAbsences();
}
