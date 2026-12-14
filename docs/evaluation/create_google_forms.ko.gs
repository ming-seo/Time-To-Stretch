/**
 * Creates the three Korean pilot forms from pilot-questionnaire.ko.md and one response spreadsheet.
 * Run createPilotForms() once at https://script.google.com. Every run creates a new set.
 * The links are printed in the execution log.
 */

const WORKLOAD = [
  ['A1. 이 과정은 정신적으로 얼마나 힘들었습니까?', '매우 낮음', '매우 높음'],
  ['A2. 이 과정은 신체적으로 얼마나 힘들었습니까?', '매우 낮음', '매우 높음'],
  ['A3. 이 과정의 속도가 얼마나 급하거나 쫓기는 느낌이었습니까?', '매우 낮음', '매우 높음'],
  ['A4. 요청받은 일을 얼마나 성공적으로 해냈습니까?', '완벽함', '실패'],
  ['A5. 그만큼 해내기 위해 얼마나 노력해야 했습니까?', '매우 낮음', '매우 높음'],
  ['A6. 얼마나 불안하거나, 낙담하거나, 짜증 나거나, 스트레스를 받거나, 성가셨습니까?', '매우 낮음', '매우 높음'],
];

const REMINDER = [
  'B1. 스트레칭이 필요한 때에 알림이 왔다.',
  'B2. 알림이 내가 하던 일을 방해했다.',
  'B3. 제안된 스트레칭이 그때 내 몸에서 뻐근한 부위에 맞았다.',
  'B4. 스트레칭 강도가 나에게 적당했다.',
  'B5. 알림을 받고 스트레칭을 하고 싶어졌다.',
  'B6. 이 모드를 계속 사용하고 싶다.',
  'B7. 루틴에 포함된 스트레칭이 나의 필요에 맞았다.',
  'B8. 루틴이 내 몸에 힘든 동작을 피해 주었다.',
  'B9. 스트레칭 방식을 내가 조절할 수 있다고 느꼈다.',
  'B10. 스트레칭 후 몸이 덜 뻐근했다.',
];

const USABILITY = [
  'C1. 이 앱을 자주 사용하고 싶다.',
  'C2. 이 앱은 불필요하게 복잡하다.',
  'C3. 이 앱은 사용하기 쉬웠다.',
  'C4. 이 앱을 사용하려면 기술을 잘 아는 사람의 도움이 필요할 것 같다.',
  'C5. 이 앱의 여러 기능이 잘 통합되어 있다.',
  'C6. 이 앱은 일관성이 너무 부족하다.',
  'C7. 대부분의 사람이 이 앱의 사용법을 매우 빨리 익힐 것 같다.',
  'C8. 이 앱은 사용하기 매우 번거로웠다.',
  'C9. 이 앱을 자신 있게 사용할 수 있었다.',
  'C10. 이 앱을 제대로 사용하기까지 배워야 할 것이 많았다.',
];

const SETTINGS = [
  'D1. 스트레칭 강도를 설정할 수 있는 것이 유용했다.',
  'D2. 루틴을 원하는 대로 바꿀 수 있는 것이 유용했다.',
  'D3. 움직이기 힘든 부위를 표시할 수 있는 것이 유용했다.',
  'D4. 개인 설정은 시간을 들여 할 만한 가치가 있었다.',
];

const CAMERA = [
  'E1. 내가 스트레칭을 완료했는지에 대한 앱의 판정을 신뢰했다.',
  'E2. 카메라가 내 동작을 확인하는 것이 불편했다.',
];

function createPilotForms() {
  const sheet = SpreadsheetApp.create('Time To Stretch 파일럿 - 응답 (한국어)');

  const modeB = newForm_('스트레칭 알림 연구 설문 - 모드 B',
    '방금 사용한 모드 B만 떠올리며 답해 주세요.', sheet);
  addWorkload_(modeB);
  addExperience_(modeB);
  addUsability_(modeB);

  const modeA = newForm_('스트레칭 알림 연구 설문 - 모드 A',
    '방금 사용한 모드 A만 떠올리며 답해 주세요.', sheet);
  addWorkload_(modeA);
  addExperience_(modeA);
  addUsability_(modeA);
  addSettings_(modeA);

  const final = newForm_('스트레칭 알림 연구 설문 - 마지막',
    '두 모드를 모두 사용한 뒤 답해 주세요.', sheet);
  addCamera_(final);
  final.addPageBreakItem().setTitle('모드 선호');
  final.addMultipleChoiceItem()
    .setTitle('F1. 앞으로 어떤 모드를 계속 사용하고 싶습니까?')
    .setChoiceValues(['모드 A', '모드 B', '상관없음', '둘 다 사용하고 싶지 않음'])
    .setRequired(true);
  final.addParagraphTextItem().setTitle('그 이유는 무엇입니까?').setRequired(true);
  final.addParagraphTextItem()
    .setTitle('F2. 그 밖에 하고 싶은 말이 있다면 자유롭게 적어 주세요. (선택)')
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
    .setDescription(instruction + '\n\n정답은 없으니 느낀 대로 답해 주세요.')
    .setCollectEmail(false)
    .setProgressBar(true)
    .setDestination(FormApp.DestinationType.SPREADSHEET, sheet.getId());
  form.addTextItem()
    .setTitle('참가자 ID')
    .setHelpText('연구자에게 받은 ID를 입력해 주세요. 이름은 적지 마세요.')
    .setRequired(true);
  return form;
}

// NASA-TLX on an 11-point scale (Google Forms scales stop at 10). Multiply by 10 to get 0-100.
function addWorkload_(form) {
  form.addPageBreakItem()
    .setTitle('작업 부담')
    .setHelpText('이 모드를 사용하면서 알림을 받고 스트레칭을 마칠 때까지의 과정이 평소 어땠는지 떠올려 주세요. ' +
      '각 척도의 양 끝 설명을 확인하고 답해 주세요.');
  WORKLOAD.forEach(function (item) { addScale_(form, item[0], 0, 10, item[1], item[2]); });
}

function addExperience_(form) {
  form.addPageBreakItem()
    .setTitle('알림과 스트레칭 경험')
    .setHelpText('각 문장에 얼마나 동의하십니까?');
  REMINDER.forEach(function (title) { addAgreement_(form, title, 7); });
}

function addSettings_(form) {
  form.addPageBreakItem()
    .setTitle('개인 설정')
    .setHelpText('각 문장에 얼마나 동의하십니까?');
  SETTINGS.forEach(function (title) { addAgreement_(form, title, 7); });
}

function addCamera_(form) {
  form.addPageBreakItem()
    .setTitle('카메라 확인')
    .setHelpText('각 문장에 얼마나 동의하십니까?');
  CAMERA.forEach(function (title) { addAgreement_(form, title, 7); });
}

function addUsability_(form) {
  form.addPageBreakItem()
    .setTitle('앱 사용성')
    .setHelpText("'이 앱'은 방금 사용한 모드의 앱을 뜻합니다. 판단하기 어려우면 3을 선택해 주세요.");
  USABILITY.forEach(function (title) { addAgreement_(form, title, 5); });
}

function addAgreement_(form, title, max) {
  return addScale_(form, title, 1, max, '전혀 동의하지 않음', '매우 동의함');
}

function addScale_(form, title, min, max, minLabel, maxLabel) {
  return form.addScaleItem()
    .setTitle(title)
    .setBounds(min, max)
    .setLabels(minLabel, maxLabel)
    .setRequired(true);
}
