/**
 * Creates the three pilot forms from pilot-questionnaire.md and one response spreadsheet.
 * Run createPilotForms() once at https://script.google.com. Every run creates a new set.
 * The links are printed in the execution log.
 */

const WORKLOAD = [
  ['A1. How mentally demanding was the task?', 'Very low', 'Very high'],
  ['A2. How physically demanding was the task?', 'Very low', 'Very high'],
  ['A3. How hurried or rushed was the pace of the task?', 'Very low', 'Very high'],
  ['A4. How successful were you in accomplishing what you were asked to do?', 'Perfect', 'Failure'],
  ['A5. How hard did you have to work to accomplish your level of performance?', 'Very low', 'Very high'],
  ['A6. How insecure, discouraged, irritated, stressed, and annoyed were you?', 'Very low', 'Very high'],
];

const REMINDER = [
  'B1. The reminders came when I needed to stretch.',
  'B2. The reminders interrupted what I was doing.',
  'B3. The suggested stretches matched the part of my body that felt stiff at the time.',
  'B4. The intensity of the stretches was right for me.',
  'B5. The reminders made me want to stretch.',
  'B6. I would like to keep using this mode.',
  'B7. The stretches in the routine suited my needs.',
  'B8. The routine avoided movements that were difficult for my body.',
  'B9. I felt in control of how I stretched.',
  'B10. My body felt less stiff after the stretches.',
];

const USABILITY = [
  'C1. I think that I would like to use this system frequently.',
  'C2. I found the system unnecessarily complex.',
  'C3. I thought the system was easy to use.',
  'C4. I think that I would need the support of a technical person to be able to use this system.',
  'C5. I found the various functions in this system were well integrated.',
  'C6. I thought there was too much inconsistency in this system.',
  'C7. I would imagine that most people would learn to use this system very quickly.',
  'C8. I found the system very cumbersome to use.',
  'C9. I felt very confident using the system.',
  'C10. I needed to learn a lot of things before I could get going with this system.',
];

const SETTINGS = [
  'D1. Being able to set the stretch intensity was useful.',
  'D2. Being able to customize the routine was useful.',
  'D3. Being able to mark hard-to-move body parts was useful.',
  'D4. Setting my preferences was worth the effort.',
];

const CAMERA = [
  "E1. I trusted the app's judgment of whether I had completed the stretch.",
  'E2. I felt uncomfortable having the camera check my movements.',
];

function createPilotForms() {
  const sheet = SpreadsheetApp.create('Time To Stretch Pilot - Responses');

  const modeB = newForm_('Stretch Reminder Study - Mode B',
    'Please answer based only on MODE B, which you have just used.', sheet);
  addWorkload_(modeB);
  addExperience_(modeB);
  addUsability_(modeB);

  const modeA = newForm_('Stretch Reminder Study - Mode A',
    'Please answer based only on MODE A, which you have just used.', sheet);
  addWorkload_(modeA);
  addExperience_(modeA);
  addUsability_(modeA);
  addSettings_(modeA);

  const final = newForm_('Stretch Reminder Study - Final',
    'Please answer after you have used both modes.', sheet);
  addCamera_(final);
  final.addPageBreakItem().setTitle('Final preference');
  final.addMultipleChoiceItem()
    .setTitle('F1. Which mode would you rather keep using?')
    .setChoiceValues(['Mode A', 'Mode B', 'No preference', 'Neither'])
    .setRequired(true);
  final.addParagraphTextItem().setTitle('Why?').setRequired(true);
  final.addParagraphTextItem()
    .setTitle('F2. Is there anything else you would like to tell us? (Optional)')
    .setRequired(false);

  [modeB, modeA, final].forEach(function (form) {
    console.log(form.getTitle() +
      '\n  Participant link: ' + form.getPublishedUrl() +
      '\n  Edit link: ' + form.getEditUrl());
  });
  console.log('Responses: ' + sheet.getUrl());
}

function newForm_(title, instruction, sheet) {
  const form = FormApp.create(title, true);
  // create() only names the file; the title participants see is set separately.
  form.setTitle(title)
    .setDescription(instruction + '\n\nThere are no right or wrong answers.')
    .setCollectEmail(false)
    .setProgressBar(true)
    .setDestination(FormApp.DestinationType.SPREADSHEET, sheet.getId());
  form.addTextItem()
    .setTitle('Participant ID')
    .setHelpText('Enter the ID given to you by the researcher. Do not enter your name.')
    .setRequired(true);
  return form;
}

// NASA-TLX on an 11-point scale (Google Forms scales stop at 10). Multiply by 10 to get 0-100.
function addWorkload_(form) {
  form.addPageBreakItem()
    .setTitle('Workload')
    .setHelpText('Think about your typical experience while using this mode, ' +
      'from receiving a reminder to finishing the stretch. ' +
      'Check the labels at both ends of each scale.');
  WORKLOAD.forEach(function (item) { addScale_(form, item[0], 0, 10, item[1], item[2]); });
}

function addExperience_(form) {
  form.addPageBreakItem()
    .setTitle('Reminder and stretching experience')
    .setHelpText('How much do you agree with each statement?');
  REMINDER.forEach(function (title) { addAgreement_(form, title, 7); });
}

function addSettings_(form) {
  form.addPageBreakItem()
    .setTitle('Personal settings')
    .setHelpText('How much do you agree with each statement?');
  SETTINGS.forEach(function (title) { addAgreement_(form, title, 7); });
}

function addCamera_(form) {
  form.addPageBreakItem()
    .setTitle('Camera check')
    .setHelpText('How much do you agree with each statement?');
  CAMERA.forEach(function (title) { addAgreement_(form, title, 7); });
}

function addUsability_(form) {
  form.addPageBreakItem()
    .setTitle('App usability')
    .setHelpText('"The system" means the app in the mode you have just used. If you are unsure, choose 3.');
  USABILITY.forEach(function (title) { addAgreement_(form, title, 5); });
}

function addAgreement_(form, title, max) {
  return addScale_(form, title, 1, max, 'Strongly disagree', 'Strongly agree');
}

function addScale_(form, title, min, max, minLabel, maxLabel) {
  return form.addScaleItem()
    .setTitle(title)
    .setBounds(min, max)
    .setLabels(minLabel, maxLabel)
    .setRequired(true);
}
