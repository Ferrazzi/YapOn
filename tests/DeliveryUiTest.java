package com.ferra.directchat;

public final class DeliveryUiTest {
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    public static void main(String[] args)throws Exception{
        String n="Box";
        pass(DeliveryUi.message(DeliveryUi.State.UNAVAILABLE,n,false,20).equals("Box non è disponibile\nInvio in coda · riprovo tra 20 s"),"offline message shows contact and real retry countdown");
        pass(DeliveryUi.message(DeliveryUi.State.UNAVAILABLE,n,false,0).endsWith("riprovo automaticamente"),"unknown retry time not invented");
        pass(DeliveryUi.header(DeliveryUi.State.UNAVAILABLE,n,false).equals("Box non è disponibile"),"unreachable peer simple header");
        pass(DeliveryUi.message(DeliveryUi.State.NO_NETWORK,n,false,20).equals("Invio in coda · Internet non disponibile"),"local network problem distinguished");
        pass(DeliveryUi.message(DeliveryUi.State.PAUSED,n,false,20).contains("connessione sospesa"),"paused connection distinguished");
        pass(DeliveryUi.message(DeliveryUi.State.STARTING,n,false,20).contains("connessione in corso"),"bootstrap has simple copy");
        pass(DeliveryUi.message(DeliveryUi.State.QUEUED,n,false,0).equals("Invio in coda"),"connected queued item distinct from completion");
        pass(DeliveryUi.message(DeliveryUi.State.SENDING,n,false,0).equals("Invio in corso…"),"active transfer");
        pass(DeliveryUi.message(DeliveryUi.State.CONFIRMING,n,false,0).equals("In attesa di conferma"),"waiting for receipt is not delivery");
        pass(DeliveryUi.message(DeliveryUi.State.UNAVAILABLE,"Amici",true,0).startsWith("Destinatari non disponibili"),"group does not misidentify its name as an offline peer");
        pass(DeliveryUi.showProgress(DeliveryUi.State.SENDING)&&DeliveryUi.showProgress(DeliveryUi.State.CONFIRMING),"progress during active transfer");
        for(DeliveryUi.State state:DeliveryUi.State.values()){
            String value=DeliveryUi.message(state,n,false,1);
            pass(!value.contains("Onion")&&!value.contains("SOCKS")&&!value.contains("Tor"),"no diagnostics in message "+state);
        }
        pass(!DeliveryUi.showProgress(DeliveryUi.State.UNAVAILABLE)&&!DeliveryUi.showProgress(DeliveryUi.State.QUEUED),"no fake progress while queued");
        pass(DeliveryUi.secondsUntilRetry(1000,10000,1001)==10,"retry rounded up");
        pass(DeliveryUi.secondsUntilRetry(1000,10000,10500)==1,"retry approaches zero");
        pass(DeliveryUi.secondsUntilRetry(1000,10000,12000)==0&&DeliveryUi.secondsUntilRetry(-1,10000,0)==0,"elapsed or absent delay not shown");
        SignalCrypto identity=new SignalCrypto(SignalCrypto.random(32));
        String code=identity.code;
        pass(ContactProfile.storedName(code,"Box",false,false).equals("Box"),"authenticated cached name retained");
        pass(ContactProfile.storedName(code,"Renamed locally",true,false).equals("Contatto "+Alias.shortCode(code).substring(0,4)),"legacy alias does not masquerade as profile");
        pass(ContactProfile.storedName("group:demo","Amici",true,true).equals("Amici"),"group title remains unaffected");
        pass(ContactProfile.storedName("invalid","Old local name",true,false).equals("Contatto"),"invalid legacy alias uses neutral placeholder");
        System.out.println("DELIVERY UI / PROFILE ASSERTIONS: "+checks);
    }
}
