(()=>{
		const today = new Date();
		let currentMonth = today.getMonth();
		let currentYear = today.getFullYear();

		const calendarBody = document.getElementById('calendar-body');

		const badgesConfig = {};
		const atividadesData = document.getElementById('atividades-prof-data');
		if (atividadesData?.dataset.rendered === 'true') {
			Object.keys(badgesConfig).forEach(key => delete badgesConfig[key]);
			atividadesData.querySelectorAll('.atividade-prof-item').forEach(el => {
				badgesConfig[`${el.dataset.year}-${el.dataset.month}-${el.dataset.day}`] = 'orange';
			});
		}

		function generateCalendar(month, year) {
			calendarBody.innerHTML = '';

			const firstDayIndex = new Date(year, month, 1).getDay();
			const totalDaysInMonth = new Date(year, month + 1, 0).getDate();
			const prevMonthDays = new Date(year, month, 0).getDate();

			let dayCounter = 1;
			let nextMonthCounter = 1;

			for (let r = 0; r < Math.ceil((firstDayIndex + totalDaysInMonth) / 7); r++) {
				const row = document.createElement('tr');

				for (let d = 0; d < 7; d++) {
					const cell = document.createElement('td');
					const cellIndex = r * 7 + d;

					if (cellIndex < firstDayIndex) {
						cell.classList.add('muted');
						cell.textContent = prevMonthDays - (firstDayIndex - 1 - cellIndex);
					} else if (dayCounter <= totalDaysInMonth) {
						const dateKey = `${year}-${month}-${dayCounter}`;

						if (badgesConfig[dateKey] || (year === today.getFullYear() && month === today.getMonth() && dayCounter === today.getDate())) {
							const badge = document.createElement('span');
							badge.className = `day-badge ${badgesConfig[dateKey] || 'orange'}`;
							badge.textContent = dayCounter;
							cell.appendChild(badge);
						} else {
							cell.textContent = dayCounter;
						}
						dayCounter++;
					} else {
						cell.classList.add('muted');
						cell.textContent = nextMonthCounter++;
					}

					row.appendChild(cell);
				}

				calendarBody.appendChild(row);
			}
		}

		function setupDropdown(dropdownId, onChangeCallback) {
			const dropdown = document.getElementById(dropdownId);
			const trigger = dropdown.querySelector('.dropdown-trigger');
			const selectedText = dropdown.querySelector('.dropdown-selected');
			const menu = dropdown.querySelector('.dropdown-menu');
            if (dropdownId === 'dropdown-year') {
                menu.replaceChildren();
                for(let y=currentYear-2;y<=currentYear+2;y++){const option=document.createElement('div');option.className='dropdown-option';option.dataset.value=y;option.textContent=y;menu.append(option);}
            }
            const options = dropdown.querySelectorAll('.dropdown-option');
            const value = dropdownId === 'dropdown-month' ? currentMonth : currentYear;
            options.forEach(option=>{const selected=Number(option.dataset.value)===value;option.classList.toggle('selected',selected);if(selected)selectedText.textContent=option.textContent;});

			trigger.addEventListener('click', (e) => {
				e.stopPropagation();
				document.querySelectorAll('.custom-dropdown').forEach(d => {
					if (d !== dropdown) d.classList.remove('open');
				});
				dropdown.classList.toggle('open');
			});

			options.forEach(option => {
				option.addEventListener('click', () => {
					options.forEach(opt => opt.classList.remove('selected'));
					option.classList.add('selected');
					selectedText.textContent = option.textContent;
					dropdown.classList.remove('open');
					onChangeCallback(parseInt(option.getAttribute('data-value')));
				});
			});
		}

		setupDropdown('dropdown-month', (val) => {
			currentMonth = val;
			generateCalendar(currentMonth, currentYear);
		});

		setupDropdown('dropdown-year', (val) => {
			currentYear = val;
			generateCalendar(currentMonth, currentYear);
		});

		document.addEventListener('click', () => {
			document.querySelectorAll('.custom-dropdown').forEach(dropdown => {
				dropdown.classList.remove('open');
			});
		});

		generateCalendar(currentMonth, currentYear);
})();
