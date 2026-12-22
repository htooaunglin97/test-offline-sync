import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NotFoundPage } from './not-found-page';

describe('NotFoundPage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [NotFoundPage],
      providers: [provideRouter([])],
    }).compileComponents();
  });

  it('explains the missing page and links back to the overview', () => {
    const fixture = TestBed.createComponent(NotFoundPage);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('h1')?.textContent).toContain('Page not found');
    const backLink = element.querySelector<HTMLAnchorElement>('a.home-link');
    expect(backLink?.textContent).toContain('Back to overview');
    expect(backLink?.getAttribute('href')).toBe('/');
  });
});
