const cases = document.querySelector('#cases');
if (cases) {
    const add = document.querySelector('#add-case');
    const template = document.querySelector('#case-template');
    const updateButtons = () => {
        const rows = cases.querySelectorAll('.case-row');
        add.disabled = rows.length >= 8;
        for (const row of rows) {
            row.querySelector('[data-remove-case]').disabled = rows.length === 1;
        }
    };
    add.addEventListener('click', () => {
        cases.append(template.content.cloneNode(true));
        cases.lastElementChild.querySelector('textarea').focus();
        updateButtons();
    });
    cases.addEventListener('click', event => {
        const button = event.target.closest('[data-remove-case]');
        if (button && !button.disabled) {
            button.closest('.case-row').remove();
            updateButtons();
        }
    });
    updateButtons();
}

const review = document.querySelector('#review-form');
if (review) {
    const reason = review.elements.reason;
    review.addEventListener('submit', event => {
        if (event.submitter?.value === 'reject' && !reason.value.trim()) {
            event.preventDefault();
            reason.setCustomValidity('请填写驳回理由');
            reason.reportValidity();
        }
    });
    reason.addEventListener('input', () => reason.setCustomValidity(''));
}

if (document.querySelector('[data-refresh-submission]')) {
    window.setTimeout(() => window.location.reload(), 2000);
}
