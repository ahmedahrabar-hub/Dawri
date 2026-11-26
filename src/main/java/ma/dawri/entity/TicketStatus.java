package ma.dawri.entity;

    public enum TicketStatus {

        WAITING,
        CALLED,
        SERVED,
        NO_SHOW,
        CANCELLED,
        EXPIRED;

        
        public boolean isActive() {
            return this == WAITING || this == CALLED;
        }
    }


