package ma.dawri.dto;

import ma.dawri.entity.Priority;
import ma.dawri.entity.TicketSource;

/** Informations à remettre au citoyen au guichet. */
public record CounterTicketResponse(String number, String serviceName, Priority priority, TicketSource source) { }
