# Cómo configurar SMS2bot

[Русский](guide.ru.md) · [English](guide.en.md) · [Deutsch](guide.de.md) · Español · [Italiano](guide.it.md) · [Polski](guide.pl.md) · [中文](guide.zh.md) · [한국어](guide.ko.md)

SMS2bot reenvía SMS, llamadas, mensajes de chat y correos de un teléfono Android a tu propio bot de Telegram. Es gratis y de código abierto. Configurarlo lleva unos cinco minutos.

**[Descargar la app](https://github.com/Get-108/SMS2bot/releases/latest)**

## 1. Instala la app

1. Necesitas un teléfono con Android 8 o posterior. Descarga el archivo APK y ábrelo.
2. Si Android lo pregunta, permite instalar desde este origen.
3. Play Protect puede avisar de que la app accede a los SMS. Es cierto: sin ese acceso no podría reenviarlos.

## 2. Crea un bot

1. En Telegram, abre @BotFather y envía /newbot.
2. Elige un nombre y un usuario para el bot. El usuario debe terminar en «bot».
3. Copia el token, una cadena larga como 123456789:AAE… No lo compartas: da acceso total al bot.

## 3. Conecta el bot

1. En la app, abre **Bot**, pega el token y toca **Comprobar y guardar**.
2. Toca **Abrir bot** y, en Telegram, el botón de inicio. Vuelve a la app: te reconocerá por un código de un solo uso en el enlace.
3. Toca **Probar conexión**. El bot te enviará un mensaje de prueba.
4. Para recibirlos en un grupo, toca **Elegir un grupo**. Las respuestas por SMS y los códigos con PIN solo funcionan en un chat privado.

<img src="img/es-bot.webp" alt="Conexión del bot" width="230">

## 4. Elige qué reenviar

1. En la pantalla de inicio, toca **Elegir** para abrir **Qué activar en este teléfono**. La lista aparece cada vez que activas el reenvío y recuerda tu última elección.
2. Activa los SMS y las llamadas, y marca las apps de mensajería, correo y otras.
3. **Estado del teléfono** avisa de la batería, el cargador, los reinicios y los cambios de SIM. **Aviso diario** confirma una vez al día que el teléfono está en línea.
4. Toca **Activar reenvío**.

<img src="img/es-launch.webp" alt="Elección de funciones" width="230"> <img src="img/es-apps.webp" alt="Elección de apps" width="230">

## 5. Concede los permisos

- La app solo pide lo que necesitan las funciones elegidas. Para mensajería y correo hace falta acceso a las notificaciones, de donde se toma el texto.
- ¿Android no te deja activarlo? Abre la información de la app, toca ⋮ arriba y elige «Permitir ajustes restringidos». La opción aparece tras el primer intento fallido.
- Toca **Quitar restricción**; si no, por la noche los mensajes llegarán tarde. En teléfonos Xiaomi, Huawei, Honor, Oppo y Vivo, activa también el inicio automático.

<img src="img/es-home.webp" alt="Pantalla de inicio" width="230">

## Responder a los SMS desde Telegram

- En **Bot**, activa **Responder a los SMS desde Telegram**.
- En Telegram, responde al mensaje sobre un SMS o una llamada. El teléfono enviará tu texto a esa persona y el bot te dirá si salió.
- Los SMS salen de tu número y con tu tarifa. Solo tú puedes dar órdenes; el bot no responde a nadie más.

## PIN y protección de códigos

- Activa **PIN** por si alguien entra en tu Telegram. Sin él, el bot no enviará SMS. Los números se marcan con botones y no quedan en el chat.
- En **Orígenes**, elige **Mostrar con PIN**. Los mensajes con códigos llegarán sin el texto, que se abre dos minutos al introducir el PIN.
- Tras cinco intentos fallidos, todo se bloquea. Solo se desbloquea en el teléfono con **Desbloquear**.

## Varios teléfonos, un bot

- Instala la app en cada teléfono, introduce el mismo token y conecta el chat.
- En **Bot**, define **Nombre del teléfono**, por ejemplo «Casa». Los mensajes llevarán la etiqueta #Casa: tócala para ver solo los de ese teléfono.
- Con las respuestas por SMS activadas, el menú del bot muestra /phone1, /phone2, etc.: estos comandos informan del estado de cada teléfono.

## Si te roban la cuenta de Telegram

1. Toca **Pausar** en el teléfono de inmediato: los mensajes nuevos dejarán de enviarse.
2. Recupera el acceso a la cuenta y cierra las demás sesiones en los ajustes de Telegram.
3. Revoca el token anterior en @BotFather con /revoke e introduce el nuevo en la app. Cambia el PIN.

## Si algo no llega

- Abre **Registro**: ahí se ve qué se envió, qué espera conexión y por qué falló algo.
- No llega nada de una app de mensajería o correo. Comprueba que el teléfono muestra una notificación con el texto. La app no ve los chats silenciados ni el texto oculto. Los adjuntos no se reenvían.
- Sin conexión con Telegram. Si tu red lo bloquea, usa una VPN o, en **Bot**, abre **¿No hay conexión con Telegram?** e indica un proxy.
- Un código llegó tarde o está oculto. Así protege Android los códigos contra el robo. Android 15 y posteriores los ocultan a otras apps en las notificaciones, y Android 17 retiene tres horas algunos SMS con códigos: los vinculados a un sitio web o una app. En el propio teléfono el código se ve al momento.

## Qué pasa con tus datos

- La app no tiene servidor propio, anuncios ni estadísticas. Los mensajes van del teléfono directamente a Telegram, o por tu proxy o servidor si lo configuras. Los chats con bots de Telegram no tienen cifrado de extremo a extremo.
- El texto se borra del teléfono tras el envío. Los códigos ocultos se guardan cifrados hasta dos días y las entradas del registro, una semana. Al desinstalar la app se borran sus datos.
- Instala la app solo en tus teléfonos o con el consentimiento del dueño. Mientras el reenvío está activo, se muestra una notificación permanente.
