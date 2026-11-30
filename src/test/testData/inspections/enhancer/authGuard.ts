import { AuthGuard } from '@nestjs/passport';

export class <warning descr="Guard is not applied anywhere">JwtAuthGuard</warning> extends AuthGuard('jwt') {}
