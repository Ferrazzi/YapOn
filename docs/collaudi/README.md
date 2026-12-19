# Test e collaudi YapOn

Questa cartella raccoglie i risultati dei test automatici, le verifiche di
compilazione, le prove del protocollo e le procedure di collaudo dei dispositivi,
dalle prime versioni alla release corrente.

- [Procedura di collaudo su Android](COLLAUDO.txt)
- [Ultimo rapporto applicativo (3.2)](TEST_3.2_RESULTS.txt)
- [Rapporto applicativo 3.1](TEST_3.1_RESULTS.txt)
- [Verifiche compilazione storiche](BUILD_RESULTS.txt)
- [Risultati test host storici](RESULTS.txt)
- [Verifiche launcher Windows](WINDOWS_BUILD_RESULTS.txt)
- [Test Tor ControlPort](TOR_CONTROL_RESULTS.txt)

I file Java che eseguono i test e lo script Linux restano in
[`tests/`](../../tests/). Per rieseguire la suite dalla radice:

```sh
sh tests/run-host-tests.sh
python3 tools/verify_atlas.py
```

I risultati storici non sono garanzia di un collaudo effettivo sul dispositivo.
Le nuove verifiche devono indicare esplicitamente ambiente, esito e attività
ancora da provare.
