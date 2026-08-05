/**
 * Equal-length quiz options. Markup:
 * <div class="quiz" data-answer="1">
 *   <div class="quiz-q">Question?</div>
 *   <div class="quiz-options">
 *     <button type="button" data-i="0">...</button>
 *     ...
 *   </div>
 *   <div class="quiz-feedback"></div>
 * </div>
 * Optional: <p id="quiz-score"></p> for running score.
 */
function updateQuizScore() {
  const quizzes = [...document.querySelectorAll(".quiz")];
  let done = 0;
  let ok = 0;
  for (const q of quizzes) {
    if (!q.dataset.done) continue;
    done += 1;
    if (q.dataset.got === "1") ok += 1;
  }
  const el = document.getElementById("quiz-score");
  if (el) {
    el.textContent =
      done === 0
        ? `Score: 0 / 0 answered (${quizzes.length} total)`
        : `Score: ${ok} / ${done} correct (${quizzes.length} total)`;
  }
}

document.querySelectorAll(".quiz").forEach((quiz) => {
  const answer = Number(quiz.dataset.answer);
  const feedback = quiz.querySelector(".quiz-feedback");
  const buttons = [...quiz.querySelectorAll(".quiz-options button")];

  buttons.forEach((btn) => {
    btn.addEventListener("click", () => {
      if (quiz.dataset.done) return;
      quiz.dataset.done = "1";
      const i = Number(btn.dataset.i);
      const correct = i === answer;
      quiz.dataset.got = correct ? "1" : "0";
      buttons.forEach((b) => {
        const bi = Number(b.dataset.i);
        if (bi === answer) b.classList.add("correct");
        else if (bi === i) b.classList.add("wrong");
        b.disabled = true;
      });
      feedback.textContent = correct
        ? "Correct. Ask the agent if any part still feels fuzzy."
        : "Not quite. Re-read the steps above, then ask the agent why.";
      updateQuizScore();
    });
  });
});

updateQuizScore();
