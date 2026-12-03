package com.metavitae.marblation

/**
 * The commentary, from the project's own files: English clean = "Commentary Draft 3"; Spanish clean =
 * "Commentary Spanish-First Set 1"; spicy = CC's merged best-of (CC Log, 2026-11-16). The founder judges by ear,
 * in the game. Slots: {first} {second} {tenth} {new} {old} {name} {from} {to} {winner} {a} {b} {n} {fan}.
 * Three original voices: WALT (straight man), CHUY (funny man), MAC (Old Mac / Don Mac, the deadpan).
 */
object Lines {
    enum class Who { WALT, CHUY, MAC }
    class L(val who: Who, val text: String)

    /** Chuy's misreading of each pub marble's name (index = marble id). */
    val misreadEn = arrayOf("You're welcome!", "Already? We only just got here!", "Hey, I bought the last one!", "Put it on mine!",
        "Chaser's in front? Then who's chasing him?", "Shandy? So he's only half a marble?", "Cellar's going up? He's meant to be down!",
        "Snug's in front? Nice and cosy, is he?", "Dregs? That sounds about right.", "Bitter's in front? He sounds upset.")
    val misreadEs = arrayOf("¿Ahorita? ¿Ahorita cuándo?", "¿Ya mero qué? ¡Dime ya!", "Pues al rato le pregunto.", "¿Te vas? ¡Si apenas son las doce!",
        "¿La del estribo? ¡Esa ya va por la quinta!", "¿Quién estornudó?", "¡Ahí está! ¡Me debe dinero!", "¡Yo también te quiero!",
        "¿Qué hora es? ¿Ya cerramos?", "¿La cuenta? ¡Si apenas pedimos!")
    val misreadEnSpicy = arrayOf("You're welcome, you lovely lot!", "Last orders? I haven't had my first, you bastards!", "My round? I paid last time, you cheeky sod!",
        "Put it on mine! No, wait, don't!", "Chaser's in front? Then who the hell is chasing him?", "Shandy? Half a bloody marble.", "Cellar's going up? He's meant to be down, the daft sod!",
        "Snug's in front? Smug, more like.", "Dregs is in front? Story of my bloody life.", "Bitter's in front? He's got a right face on him.")
    val misreadEsSpicy = arrayOf("¿Ahorita? ¡Ahorita ni madres!", "¿Ya mero? ¡Ya mero me enojo, güey!", "¿Al rato? ¡Al rato me voy a la chingada!", "¿Ya te vas? ¡No seas culero, quédate otra!",
        "¿La del estribo? ¡Esa ya es la novena, güey!", "¿Quién estornudó? ¡Salud, cabrones!", "¡Ahí está el cabrón que me debe dinero!", "¡Yo también te quiero, pinche canica!",
        "¿Qué hora es? ¡No mames, ya cerramos!", "¿La cuenta? ¡Ni madres, si apenas voy empezando!")

    data class Bank(
        val opening: String, val toast: Array<L>, val shell: Array<L>, val shellClose: String,
        val lead: String, val climb: String, val runaway: String, val pack: String, val last: String, val photo: String,
        val finish: String, val winLight: String, val winHeavy: String, val winWonky: String,
        val gap: Array<L>, val portal: Array<L>, val heavyFalls: Array<L>, val comeback: Array<L>, val wonky: Array<L>, val mugs: Array<L>, val falls: String,
        val lastOrders: Array<L>, val bicker: Array<Array<L>>, val fanWin: String, val fanUp: String, val sneeze: String)

    private fun w(t: String) = L(Who.WALT, t); private fun c(t: String) = L(Who.CHUY, t); private fun m(t: String) = L(Who.MAC, t)

    val EN = Bank(
        opening = "Ten marbles. Nobody knows who wins. I like that.",
        toast = arrayOf(c("Glasses up! Hip hip..."), w("HOORAY!"), c("Hip hip..."), w("HOORAY!")),
        shell = arrayOf(w("And {first} takes the lead!"), c("{mis_first}"), w("No, {first} is a marble."), c("Then who's behind him?"), w("{second}."), c("{mis_second}"), w("It's a marble! And last is {tenth}."), c("{mis_tenth}")),
        shellClose = "{first} leads. {second} is second. {tenth} is last. Nothing is resolved.",
        lead = "The lead has changed. {new} is in front. {old} has noticed.",
        climb = "{name} was {from}. Now {to}. Nobody expected it, including {name}.",
        runaway = "{first} is alone. Some loneliness pays.",
        pack = "{n} marbles, one second, zero dignity.",
        last = "{tenth} is last. Last is also a place.",
        photo = "{a} and {b}, a hair apart. The hair would like a word.",
        finish = "{winner} wins. {tenth} finishes last. Both seem surprised.",
        winLight = "A Light wins. Gravity looked away.", winHeavy = "A Heavy wins. It was always going to be a Heavy. Except when it wasn't.", winWonky = "A Wonky wins. Nobody planned this, least of all the Wonky.",
        gap = arrayOf(c("FLYING! FLYING! IT'S SHINY AND IT'S FLYING!"), m("That's a Light doing what Lights do.")),
        portal = arrayOf(c("WHERE DID HE GO?! HE WENT INTO THE FLOOR!"), m("Portal. He'll be out of the hatch in a moment, annoyed.")),
        heavyFalls = arrayOf(c("HE HIT EVERYBODY! HE'S HEAVY! THEY'RE NOT!"), m("Heavy doing Heavy.")),
        comeback = arrayOf(c("THE LAST ONE ISN'T LAST! WHO MOVED?!"), m("Comeback. Beautiful. Nobody expected it, including him.")),
        wonky = arrayOf(c("THE WOBBLY ONE! NOT THERE! THERE! NO, THERE!"), m("Wonkies Funkies find lines nobody else would. He found a shortcut by accident.")),
        mugs = arrayOf(c("THEY'RE BEER MUGS! THE MARBLES ARE BEER MUGS!"), m("Magic. The pub does that after ten.")),
        falls = "The falls bring them all back together. Nobody is safe.",
        lastOrders = arrayOf(w("Last stretch!"), c("Last orders!")),
        bicker = arrayOf(
            arrayOf(w("Is a pickled egg a snack or a dare?"), c("It's a dare, Walt. It's always a dare.")),
            arrayOf(c("I could hold a pint longer than you."), w("You can't hold a conversation, Chuy.")),
            arrayOf(w("Who's buying the next round?"), c("The marble that loses. Obviously.")),
            arrayOf(c("Do you think marbles get dizzy?"), w("Watch the race, Chuy.")),
            arrayOf(w("That barman's been polishing one glass for an hour."), c("It's a very dirty glass, Walt."))),
        fanWin = "And that's the fan's pick! {fan}, you called it!",
        fanUp = "Keep an eye on {fan}. Somebody here believes in it.",
        sneeze = "Bless you!")

    val ES = Bank(
        opening = "Diez canicas. Nadie sabe quién gana. Así es la vida, compadre.",
        toast = arrayOf(c("¡Arriba!"), w("¡Abajo!"), c("¡Al centro!"), w("¡Y adentro!")),
        shell = arrayOf(w("¡Y toma la delantera {first}!"), c("{mis_first}"), w("¡{first} es una canica!"), c("¿Y quién va detrás?"), w("{second}."), c("{mis_second}"), w("¡Es una canica! Y hasta atrás va {tenth}."), c("{mis_tenth}")),
        shellClose = "{first} va primero. {second}, segundo. {tenth}, hasta atrás, como el que llega tarde a la fiesta. Y todavía falta lo bueno.",
        lead = "{new} alcanzó a {old}. No hay plazo que no se cumpla.",
        climb = "{name} iba {from}. Ahora va {to}. Más vale tarde que nunca.",
        runaway = "{first} va solo. Más vale solo que mal acompañado.",
        pack = "{n} canicas en un pañuelo. Aquí va a haber de todo.",
        last = "{tenth} va último. Lo importante es participar. Eso dicen los que van últimos.",
        photo = "{a} y {b} llegaron en un suspiro. Que lo decida la foto.",
        finish = "{winner} gana. {tenth} termina último. Así es esto: unos ganan y otros se quedan con la anécdota.",
        winLight = "Gana un Ligero. A veces el que menos pesa llega más lejos.", winHeavy = "Gana un Pesado. Pesado, pero llegó.", winWonky = "Gana un Chueco. Camino chueco, y aun así llegó derechito a la meta.",
        gap = arrayOf(c("¡VUELA! ¡BRILLA Y VUELA! ¡ÓRALE!"), m("Eso fue un Ligero. Cuando no pesas, vuelas.")),
        portal = arrayOf(c("¡¿A DÓNDE FUE?! ¡SE METIÓ AL PISO! ¡HÍJOLE!"), m("Portal. Ahorita sale por la escotilla, ya verán.")),
        heavyFalls = arrayOf(c("¡LES PASÓ POR ENCIMA! ¡ÉL PESA! ¡ELLOS NO!"), m("El Pesado pasó como aplanadora.")),
        comeback = arrayOf(c("¡EL ÚLTIMO YA NO ES EL ÚLTIMO! ¡¿QUIÉN SE MOVIÓ?!"), m("Remontada. El último será el primero... bueno, el séptimo, pero ya es algo.")),
        wonky = arrayOf(c("¡EL CHUECO! ¡AHÍ NO! ¡AHÍ! ¡NO, AHÍ!"), m("Los Chuecos encuentran caminos que nadie ve. Hoy encontró un atajo sin querer.")),
        mugs = arrayOf(c("¡SON TARROS! ¡LAS CANICAS SON TARROS DE CERVEZA!"), m("Magia. La cantina hace eso después de las diez.")),
        falls = "La cascada los vuelve a juntar. Aquí nadie está a salvo.",
        lastOrders = arrayOf(w("¡La recta final!"), c("¡Última ronda!")),
        bicker = arrayOf(
            arrayOf(w("¿La cruda se cura con caldo o con otra chela?"), c("Con otra chela, Walt. Eso lo sabe todo mundo.")),
            arrayOf(c("¿El limón y la sal son parte del trago?"), w("Son la trampa, Chuy. Siempre son la trampa.")),
            arrayOf(w("¿Quién se acabó los cacahuates?"), c("Yo no fui. Bueno, poquito.")),
            arrayOf(c("¿Tú crees que las canicas se marean?"), w("Mira la carrera, Chuy.")),
            arrayOf(w("Ese cantinero lleva una hora secando el mismo vaso."), c("Es un vaso muy sucio, Walt."))),
        fanWin = "¡Y es la canica del público! ¡{fan}, le atinaste!",
        fanUp = "Ojo con {fan}. Alguien aquí le tiene fe.",
        sneeze = "¡Salud!")

    val EN_SPICY = Bank(
        opening = "Ten marbles. Nobody knows who wins. Bloody beautiful.",
        toast = arrayOf(c("Glasses up, you lovely lot!"), w("Cheers!")),
        shell = EN.shell,
        shellClose = "{first} leads. {second} is second. {tenth} is dead last and trying his best. Nothing's resolved, mate.",
        lead = "{new} just nicked the lead off {old}. {old} is having a bloody awful evening.",
        climb = "{name} was {from}. Now {to}. Where the hell was that all night?",
        runaway = "{first} is miles clear. Smug little shit. I respect it.",
        pack = "{n} marbles, one second, zero fucks given.",
        last = "{tenth} is last. Somebody check it isn't glued down.",
        photo = "{a} and {b}. Too close to call, so I'm not calling it. The camera can take the blame.",
        finish = "{winner} wins. {tenth} is last. Both of them look shocked as shit.",
        winLight = "A Light wins. Gravity can piss off.", winHeavy = "A Heavy wins. Fat, slow and bloody glorious.", winWonky = "A Wonky wins. No idea where it was going, got there first. Inspirational, frankly.",
        gap = arrayOf(c("HOLY SHIT, IT'S FLYING!"), m("That's a Light getting air. Flew like a bastard.")),
        portal = arrayOf(c("WHERE THE HELL DID IT GO?!"), w("IT WENT IN THE BLOODY FLOOR!"), m("Portal. It'll be out the other end in a second, pissed off.")),
        heavyFalls = arrayOf(c("HE SMASHED EVERYBODY! HE'S A WRECKING BALL!"), m("Heavy, bowling through like he owns the place.")),
        comeback = arrayOf(c("LAST ISN'T LAST! WHAT THE FUCK?!"), m("Comeback. Nobody saw it coming, least of all the marble.")),
        wonky = arrayOf(c("NOT THAT WAY, YOU WOBBLY BASTARD! ...Oh. That way works."), m("Shortcut. Pure accident. It counts.")),
        mugs = arrayOf(c("THEY'RE BLOODY BEER MUGS!"), m("Magic. Don't ask. Drink.")),
        falls = "The falls drag the whole bloody pack back together.",
        lastOrders = arrayOf(w("Last stretch!"), c("Last orders, you animals!")),
        bicker = arrayOf(
            arrayOf(c("That pickled egg has been in the jar since before I was born."), w("It's seen things, Chuy.")),
            arrayOf(w("Has 'one more and we'll go' ever, once, been one?"), c("Not in this bloody pub.")),
            arrayOf(c("The coffee machine is the real boss here."), w("It's a pub, Chuy. There's no coffee machine.")),
            arrayOf(w("Can you fart in a space suit?"), c("It just stays with you, Walt. Forever."))),
        fanWin = "The fan's pick wins! {fan}, you lucky sod!",
        fanUp = "Watch {fan}. Somebody in here put their faith in that little bastard.",
        sneeze = "Bless you, you filthy nose!")

    val ES_SPICY = Bank(
        opening = "Diez canicas. Nadie sabe quién gana. Qué chingón.",
        toast = arrayOf(c("¡Arriba los vasos!"), w("¡Salud!")),
        shell = ES.shell,
        shellClose = "{first} va primero. {second}, segundo. {tenth}, hasta atrás, echándole ganas. Nada se resuelve, compa.",
        lead = "{old} se durmió y {new} le comió el mandado. Así pasa, güey.",
        climb = "{name} iba {from}. Ya va {to}. ¿Y dónde chingados andaba toda la carrera?",
        runaway = "{first} va solo. Ni quien lo alcance, al cabrón.",
        pack = "{n} canicas pegaditas. Aquí alguien va a salir madreado.",
        last = "{tenth} va hasta atrás. A alguien le tocaba ser el pendejo de la noche.",
        photo = "{a} y {b}, de a pelito. Que lo decida la foto, yo no me meto en pedos.",
        finish = "{winner} gana. {tenth}, último. Los dos con cara de no mames.",
        winLight = "Gana un Ligero. La gravedad, que se vaya a la chingada.", winHeavy = "Gana un Pesado. Gordo, lento y bien chingón.", winWonky = "Gana un Chueco. Ni sabía pa' dónde iba y llegó primero. Como mi compadre a su casa.",
        gap = arrayOf(c("¡NO MAMES, VUELA!"), m("Ligero. Como no pesa nada, se avienta.")),
        portal = arrayOf(c("¡¿A DÓNDE CHINGADOS SE FUE?!"), w("¡SE METIÓ AL PISO, GÜEY!"), m("Portal. Ahorita sale por la escotilla, bien encabronado.")),
        heavyFalls = arrayOf(c("¡SE LOS LLEVÓ A TODOS ENTRE LAS PATAS!"), m("El Pesado. Pasó como camión sin frenos.")),
        comeback = arrayOf(c("¡EL ÚLTIMO YA NO ES EL ÚLTIMO! ¡¿QUÉ PEDO?!"), m("Remontada. Ni él se la creía.")),
        wonky = arrayOf(c("¡POR AHÍ NO, CABRÓN! ¡POR AHÍ... ah, no, sí, por ahí sí!"), m("Atajo. De pura chiripa, pero cuenta.")),
        mugs = arrayOf(c("¡SON TARROS, NO MAMES!"), m("Magia. No pregunten. Tomen.")),
        falls = "La cascada los junta otra vez. Aquí se arma el desmadre.",
        lastOrders = arrayOf(w("¡La recta final!"), c("¡La última y nos vamos... mentira!")),
        bicker = arrayOf(
            arrayOf(w("¿Quién se acabó los cacahuates de la mesa de al lado?"), c("Ni idea, güey. ¿Quieres?")),
            arrayOf(c("¿«Una y nos vamos» alguna vez ha sido una?"), w("En esta cantina, ni madres.")),
            arrayOf(w("¿Quién se chingó el tóper del refri?"), c("Yo no fui. Bueno, poquito.")),
            arrayOf(c("¿En el espacio se puede echar un pedo?"), w("Se queda contigo, güey. Para siempre."))),
        fanWin = "¡Ganó la del público! ¡{fan}, qué suerte la tuya, cabrón!",
        fanUp = "Ojo con {fan}. Alguien aquí le apostó el corazón a esa pinche canica.",
        sneeze = "¡Salud, cochino!")

    /** Neon era: Chuy's misreadings (English: Draft 3; Spanish: the Spanish-First Set, both by the project's Chat). */
    val neonMisEn = arrayOf("Pausing!", "Play it again!", "Go back! I missed it!", "Who's ejecting?!", "Is it recording? I'm not ready!", "Skip what? The race?", "Nobody touch the antenna!", "Who's tracking him? Is he in trouble?", "Who made me a mixtape? I'm touched.", "Again? We just did that!")
    val neonMisEs = arrayOf("¡Pausando!", "¡Pásele, pásele!", "¡Rebobina, que no vi!", "¿A quién expulsan?", "¡Aquí traigo, aquí traigo!", "¡Esa maquinita se me tragó las monedas!", "¡Muévele a la antena, que se ve con rayas!", "¿Dónde dejé el control? ¡Siempre se pierde!", "¡Ya casi la agarro, ya casi!", "¿Cinta? ¡Se enredó! ¡Un lápiz, un lápiz!")

    /** The national days: Chuy's English misreadings (CC's; English only, the Spanish waits to be written Spanish-first). */
    val mxMisEn = arrayOf("Who's shooting rockets? Get down!", "Where's the candy? I want candy!", "Somebody's going to sing? Not me!", "Is it lunch already?", "A grasshopper's racing? Since when?", "A painted dragon? I need a sit-down.", "Is that a cowboy? Where's his horse?", "Did I win? Do I shout?", "Soup? In a race?", "Who's shouting? Oh. It's me.")
    val caMisEn = arrayOf("Is it syrup time?", "A moose? Indoors?", "Who's fighting? Is it hockey?", "Fries with gravy? I'm in!", "Can you? Can I what?", "He's building a dam? Now?", "Who are you calling loony?", "A hat? It's not even cold!", "He lives in there?", "Sticky! Everything's sticky!")
    val usMisEn = arrayOf("Free? Everything's free?", "Ears! Cover your ears!", "With mustard, please!", "Is there dessert?", "Don't touch the sparkly end!", "A bird? Where?", "Did he stick a feather in his cap?", "I'll have two!", "Ooooh! Aaaah!", "I see stars, Walt!")

    /** Factory and space: Chuy's misreadings (English: Draft 3; Spanish: the Spanish-First Set, both by the Chat). */
    val facMisEn = arrayOf("My shift? I'm off at five.", "Already? It's ten in the morning!", "Finally!", "Nobody told me about overtime!", "Four men? I only see one marble.", "Is it riveting? He doesn't look it.", "Gasket? Is that a basket?", "I'm here! Don't write me down as late!", "Safety first? That's a first.", "Who called the inspector?! Hide the coffee machine!")
    val facMisEs = arrayOf("¿Mi turno? ¡Yo entro hasta las cuatro!", "¡Qué rápido! ¡Si apenas son las diez!", "¡Por fin!", "¡Nadie me avisó de las horas extra!", "¿Ya cayó la quincena? ¡Voy al banco!", "¿Aguinaldo? ¿Ya es diciembre?", "¡A este le falta un tornillo!", "¿De quién es este casco?", "¿Ya chequé? ¡No me descuenten!", "¿El capataz? Ay, no... ¿quién lo llamó?")
    val spaMisEn = arrayOf("A comet! Everybody make a wish!", "Behind the Moon? The dark side?", "I thought Pluto got fired.", "A year? So he finishes next November?", "Who turned off the lights?!", "Round again? Make him go forward!", "Is he exploding? Somebody duck!", "Duck! Everybody duck!", "Where did he go? He's in the hole!", "Do we have a problem? Walt, do we have a problem?")
    val spaMisEs = arrayOf("¡Pide un deseo!", "¿Atrás de la Luna? ¿Del lado oscuro?", "Yo pensé que ya lo habían corrido.", "¿Un año? ¡Entonces llega hasta el año que entra!", "¡Otra vez se fue la luz!", "¿Otra vuelta? ¡Que avance!", "¿Nova? ¿No va? ¡Pues sí va!", "¡Agáchense!", "¿A dónde se fue? ¡Se metió al hoyo!", "¿Tenemos un problema? Walt, ¿tenemos un problema?")

    fun bank(es: Boolean, spicy: Boolean, theme: com.metavitae.marblation.engine.Theme = com.metavitae.marblation.engine.Theme.PUB): Bank {
        val b = if (es) (if (spicy) ES_SPICY else ES) else (if (spicy) EN_SPICY else EN)
        val none = arrayOf<L>(); val noBicker = arrayOf<Array<L>>()
        when (theme) {
            com.metavitae.marblation.engine.Theme.MEXICO -> return if (es) b.copy(toast = arrayOf(c("¡Viva México!"), w("¡Viva!")), lastOrders = arrayOf(w("¡Última vuelta!")), mugs = none, bicker = noBicker, sneeze = "")
                else b.copy(toast = arrayOf(c("¡Viva México!"), w("¡Viva!")), lastOrders = arrayOf(w("Last lap!"), c("¡Ándale, ándale!")), sneeze = "Cohete!",
                    mugs = arrayOf(c("THEY'RE LOTERÍA CARDS! THE MARBLES ARE CARDS!"), m("La Lotería. Everyone's a card for a moment.")),
                    bicker = arrayOf(arrayOf(w("Are tamales breakfast or dinner?"), c("Both, Walt. And second dinner.")), arrayOf(c("Can I break the piñata?"), w("After the race, Chuy.")), arrayOf(w("Who's doing the Grito tonight?"), c("Me. I've been practising since June."))))
            com.metavitae.marblation.engine.Theme.CANADA -> return if (es) b.copy(toast = none, lastOrders = arrayOf(w("¡Última vuelta!")), mugs = none, bicker = noBicker, sneeze = "")
                else b.copy(toast = arrayOf(c("Happy Canada Day!"), w("Cheers, everybody!")), lastOrders = arrayOf(w("Last lap!"), c("Skates on!")), sneeze = "Slapshot!",
                    mugs = arrayOf(c("THEY'RE GLOWING! NORTHERN LIGHTS!"), m("The aurora. Free of charge.")),
                    bicker = arrayOf(arrayOf(w("Is poutine a meal or a snack?"), c("It's a lifestyle, Walt.")), arrayOf(c("Why is everyone here so polite?"), w("Sorry, what?")), arrayOf(w("Could a moose win this race?"), c("A moose wins every race. Nobody argues with a moose."))))
            com.metavitae.marblation.engine.Theme.USA -> return if (es) b.copy(toast = none, lastOrders = arrayOf(w("¡Última vuelta!")), mugs = none, bicker = noBicker, sneeze = "")
                else b.copy(toast = arrayOf(c("Happy Fourth of July!"), w("Let's hear it!")), lastOrders = arrayOf(w("Final lap!"), c("Light the fuse!")), sneeze = "Liftoff!",
                    mugs = arrayOf(c("FIREWORKS! THEY TURNED INTO FIREWORKS!"), m("Every marble gets its own little show.")),
                    bicker = arrayOf(arrayOf(w("A hot dog: sandwich or not?"), c("Don't start that again.")), arrayOf(c("How many fireworks is too many?"), w("We'll find out tonight, Chuy.")), arrayOf(w("Apple pie or cheeseburger?"), c("Cheeseburger, then pie. I'm not a monster."))))
            com.metavitae.marblation.engine.Theme.FACTORY -> return if (es) facEs(b)
                else b.copy(toast = arrayOf(c("Everybody whistle! Shift's starting!"), w("Hard hats on!")), lastOrders = arrayOf(w("Last lap!"), c("Clock-out time!")), sneeze = "Piston!",
                    mugs = arrayOf(c("THEY'RE SAUSAGES! THE MARBLES ARE SAUSAGES!"), m("The sausage machine. They'll pop back. Probably.")),
                    bicker = arrayOf(arrayOf(w("Does the coffee machine count as machinery?"), c("It's the only machine that matters, Walt.")), arrayOf(c("Who gets the hard hat today?"), w("Not you. Not after last time.")), arrayOf(w("Is the foreman a robot?"), c("He hasn't blinked since 1987."))))
            com.metavitae.marblation.engine.Theme.SPACE -> return if (es) spaEs(b)
                else b.copy(toast = arrayOf(c("Ten, nine, eight..."), w("Ignition!")), lastOrders = arrayOf(w("Last lap!"), c("Engines to full!")), sneeze = "Stage separation!",
                    mugs = arrayOf(c("THEY'RE BEING ABDUCTED! THEY'RE COWS NOW!"), m("Abduction. They'll be returned. Slightly confused.")),
                    bicker = arrayOf(arrayOf(w("Do astronauts get the hiccups?"), c("Only on the way down, Walt.")), arrayOf(c("What would the Moon taste like?"), w("Cheese. Everybody knows that, Chuy.")), arrayOf(w("Why is it called a light-year?"), c("Because it's a heavy month."))))
            else -> {}
        }
        if (theme != com.metavitae.marblation.engine.Theme.NEON) return b
        // the neon era's own rituals and moments; the Spanish keeps only what was written Spanish-first
        return if (es) neonEs(b)
        else b.copy(toast = arrayOf(c("Make it a wave!"), w("Come on, the wave!")), lastOrders = arrayOf(w("Final round!"), c("Insert coin!")),
            mugs = arrayOf(c("THEY'RE PIXELS! THE MARBLES TURNED INTO PIXELS!"), m("Instant photo. They'll develop back in a second.")), sneeze = "Bass drop!",
            bicker = arrayOf(arrayOf(w("Who'd win at an arcade game in 1985?"), c("Me. I had a lucky coin.")), arrayOf(c("Can you rewind a cassette with a pencil?"), w("Only if you've got all night, Chuy.")), arrayOf(w("Who made the best mixtape?"), c("Me. Side B was all one song."))))
    }
    // ---- Spanish Batch 1 (the Chat, 2026-11-18), written Spanish-first; ids N/F/E kept so the founder can judge by number
    private fun neonEs(b: Bank) = b.copy(toast = arrayOf(c("¡La ola!"), w("¡La ola!")),
        bicker = arrayOf(
            arrayOf(c("Yo sí me acuerdo del videoclub. Había que rebobinar o te cobraban."), w("Te cobraban por no rebobinar, Chuy. Era una multa por flojo.")),   // N1
            arrayOf(c("Para sintonizar la tele había que subirse al techo."), w("Y el de abajo gritaba: \"¿ya se ve?\""), c("¡Ya se ve! ¡No, ya no! ¡Ya sí!")),   // N2
            arrayOf(c("Yo bailé en los quince años de mi prima. Con saco de hombreras."), w("Las hombreras eran de tu papá."), c("Por eso me quedaban tan bien.")),   // N3
            arrayOf(c("Mi tío tenía la maquinita en la tienda."), w("Todos tenían un tío con la maquinita, Chuy."), c("Pero el mío me dejaba jugar. Cuando no veía nadie.")),   // N4
            arrayOf(c("Las pilas siempre se acababan en la mera canción buena."), w("Eso no era de los ochenta, eso es la vida."))),   // N5
        mugs = arrayOf(c("¡SE HICIERON CUADRITOS! ¡SE HICIERON CUADRITOS!"), m("Foto instantánea. Salieron movidas, como en todas las fotos de familia.")),   // N6
        sneeze = "¡SUBAN EL VOLUMEN! ¡SUBAN EL VOLUMEN!",   // N7
        falls = "Cascada de luz. Las canicas salen brillando, como el que acaba de ligar.",   // N8
        lastOrders = arrayOf(w("¡Última vuelta! ¡Todos con las manos arriba!"), c("¡Y el que no las levante, que invite la siguiente!"), m("La última canción siempre es la que más se baila.")))   // N9

    private fun facEs(b: Bank) = b.copy(
        toast = arrayOf(w("¡Compañeros, a sus puestos!"), c("¡A sus puestos!"), w("¡Y que no falte el café!"), c("¡Y que no falte el café!")),   // F1
        bicker = arrayOf(
            arrayOf(c("Yo creo que la máquina del café es la verdadera jefa."), w("Es la única que nunca falla."), c("Excepto el viernes."), w("Excepto el viernes.")),   // F2
            arrayOf(c("Hoy cayó la quincena."), w("Hoy cae, mañana ya se fue."), c("¡Si apenas la vi pasar!")),   // F3
            arrayOf(c("¿Y el casco, quién lo cuida?"), w("El que se lo pone."), c("Entonces yo no, que me despeina.")),   // F4
            arrayOf(c("Dicen que el lunes es el peor día."), w("¿Y el peor?"), c("El día después del puente."))),   // F5
        mugs = arrayOf(c("¡SE VOLVIERON SALCHICHAS! ¡ME DIO HAMBRE!"), m("Salchichas. Nadie pregunta de qué están hechas. Aquí tampoco.")),   // F6
        sneeze = "¡PUM! ¡POR LOS AIRES!",   // F7
        falls = "Acero fundido. Salen al rojo vivo y se enfrían con un silbido; como yo cuando me dicen \"ahorita vemos lo del aumento\".",   // F8
        lastOrders = arrayOf(w("¡Última vuelta! ¡Ya casi suena el silbato!"), c("¡Que suene, que suene, que ya me quiero ir a mi casa!"), m("Dicen que el que trabaja con ganas sale a tiempo. Nadie lo ha comprobado.")))   // F9

    private fun spaEs(b: Bank) = b.copy(toast = arrayOf(c("¡Diez, nueve, ocho…!"), w("¡Ignición!")),
        bicker = arrayOf(
            arrayOf(c("¿Y si los aliens ya vinieron?"), w("¿Y por qué no se quedaron?"), c("Porque no encontraron dónde estacionarse.")),   // E1
            arrayOf(c("En la Luna no hay tráfico, ¿verdad?"), w("No hay nadie."), c("Entonces ahí sí llegaría a tiempo.")),   // E2
            arrayOf(c("Mi mamá me decía: \"un día te voy a mandar a la Luna\"."), w("Y ya viste que no te mandó."), c("Todavía.")),   // E3
            arrayOf(c("¿Cuánto cuesta el viaje a Marte?"), w("Mucho."), c("¿Y me lo dan a meses sin intereses?")),   // E4
            arrayOf(c("Dicen que en el espacio nadie te oye gritar."), w("Eso lo dicen de las películas, Chuy. Tú sí te oyes."))),   // E5
        mugs = arrayOf(c("¡VACAS! ¡SE VOLVIERON VACAS! ¡MUUU!"), m("Se los llevó el plato volador y los devolvió en vacas. Eso no estaba en el contrato.")),   // E6
        sneeze = "¡DESPEGUE! ¡ADIÓS, TIERRA!",   // E7
        falls = "Cascada al revés. Aquí hasta el agua se equivoca de dirección.",   // E8
        lastOrders = arrayOf(w("¡Última vuelta! ¡Todos con el cinturón puesto!"), c("¡Yo no traía!"), m("En el espacio nadie lo trae. Y aun así llegan.")))   // E9

    fun misread(es: Boolean, spicy: Boolean, theme: com.metavitae.marblation.engine.Theme = com.metavitae.marblation.engine.Theme.PUB) =
        if (theme == com.metavitae.marblation.engine.Theme.NEON) (if (es) neonMisEs else neonMisEn)
        else if (theme == com.metavitae.marblation.engine.Theme.MEXICO) (if (es) arrayOf() else mxMisEn)
        else if (theme == com.metavitae.marblation.engine.Theme.CANADA) (if (es) arrayOf() else caMisEn)
        else if (theme == com.metavitae.marblation.engine.Theme.USA) (if (es) arrayOf() else usMisEn)
        else if (theme == com.metavitae.marblation.engine.Theme.FACTORY) (if (es) facMisEs else facMisEn)
        else if (theme == com.metavitae.marblation.engine.Theme.SPACE) (if (es) spaMisEs else spaMisEn)
        else if (es) (if (spicy) misreadEsSpicy else misreadEs) else (if (spicy) misreadEnSpicy else misreadEn)
}
