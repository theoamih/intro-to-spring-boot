package com.selassies.table.exception;

public class BookingRuleException extends RuntimeException {
    private final String field;
    
    public BookingRuleException(String field,String message){
        super(message);
        this.field = field;
    }
    
    public String getField(){
        return this.field;
    }
    
}
